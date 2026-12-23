import { useCallback, useRef, useState } from "react";
import { AccessibilityInfo, Alert } from "react-native";

import { useSession } from "../auth/session";
import { CHOICES_CHANGED_TEXT, failureText, windowText } from "../texts";
import { ApiError } from "./client";
import { TimetableLesson } from "./types";

/** Forbidding the time of a group's lesson forbids it to all of them: the teacher agrees. */
function askForTheGroup(lesson: TimetableLesson): Promise<boolean> {
    const names = lesson.students.map((seat) => seat.fullName).join(", ");
    return new Promise((resolve) => {
        Alert.alert(
            "Για όλη την ομάδα;",
            `Θα ισχύσει για όλους τους μαθητές του μαθήματος: ${names}. Στα επόμενα προγράμματα `
                + `κανένας τους δεν θα έχει ${lesson.subject} ${windowText(lesson)}.`,
            [
                { text: "Άκυρο", style: "cancel", onPress: () => resolve(false) },
                { text: "Ναι, για όλους", onPress: () => resolve(true) },
            ],
            { cancelable: true, onDismiss: () => resolve(false) },
        );
    });
}

function adjustFailureText(failure: unknown): string {
    if (failure instanceof ApiError && failure.status === 404) {
        return CHOICES_CHANGED_TEXT;
    }
    if (failure instanceof ApiError && failure.body.code === "CHANGED_MEANWHILE") {
        return "Κάτι άλλαξε σε αυτό το μάθημα, ίσως σβήστηκε μαθητής του. Φτιάξε νέο πρόγραμμα.";
    }
    return failureText(failure);
}

/**
 * Asks the next timetables to keep a lesson where it is, or to avoid its time. Nothing moves
 * in the timetable shown: the change holds from the next build.
 *
 * One change at a time, from the press until onAnswer is done: sendingId is its lesson.
 * onAnswer is told whether the server made the change. It is called after a failure too, to
 * read everything again: the choices may be out of date, and a change whose answer was lost
 * may have been made.
 */
export function useAdjust(onAnswer: (made: boolean) => Promise<void>) {
    const { call } = useSession();
    const [sendingId, setSendingId] = useState<number>();
    const [failure, setFailure] = useState<{ lessonId: number; text: string }>();
    // A ref, not state: a second press may come before the screen is drawn again.
    const underway = useRef(false);

    const send = useCallback(async (lesson: TimetableLesson, list: "locks" | "forbidden") => {
        if (underway.current) {
            return;
        }
        underway.current = true;
        setSendingId(lesson.id);
        setFailure(undefined);
        try {
            if (list === "forbidden" && lesson.students.length > 1
                && !await askForTheGroup(lesson)) {
                return;
            }
            let made = false;
            try {
                await call("POST", `/api/adjustments/${list}`, { lessonId: lesson.id });
                made = true;
                AccessibilityInfo.announceForAccessibility("Θα ισχύσει στο επόμενο πρόγραμμα.");
            } catch (refusal) {
                setFailure({ lessonId: lesson.id, text: adjustFailureText(refusal) });
            }
            await onAnswer(made);
        } finally {
            underway.current = false;
            setSendingId(undefined);
        }
    }, [call, onAnswer]);

    const keep = useCallback((lesson: TimetableLesson) => send(lesson, "locks"), [send]);
    const avoid = useCallback((lesson: TimetableLesson) => send(lesson, "forbidden"), [send]);
    /** Forgets the last failure, such as when the teacher looks at another choice. */
    const forget = useCallback(() => setFailure(undefined), []);

    return { keep, avoid, sendingId, failure, forget };
}
