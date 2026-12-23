import { Pressable, StyleSheet, Text, View } from "react-native";

import { AdjustmentList, TimetableLesson } from "../api/types";
import { useAdjust } from "../api/useAdjust";
import { slotText } from "../texts";
import { minutesOf } from "../time";
import { ErrorText } from "./components";
import { colors, sizes } from "./theme";

/** The students' names in one order, to compare lists that the server orders differently. */
function inOrder(names: string[]): string {
    return [...names].sort().join("\n");
}

/**
 * Whether the teacher keeps exactly this lesson: the same time, home and students, as the
 * server compares them. The region is part of the home: a host who moved has another one.
 */
export function isKept(lesson: TimetableLesson, { locks }: AdjustmentList): boolean {
    const names = inOrder(lesson.students.map((seat) => seat.fullName));
    return locks.some((lock) => lock.day === lesson.day && lock.start === lesson.start
        && lock.end === lesson.end && lock.subject === lesson.subject
        && lock.host === lesson.host && lock.region === lesson.region
        && inOrder(lock.students) === names);
}

/** Whether its time is already forbidden to every student of the lesson. */
export function isAvoided(lesson: TimetableLesson, { forbidden }: AdjustmentList): boolean {
    return lesson.students.length > 0 && lesson.students.every((seat) =>
        forbidden.some((time) => time.student === seat.fullName
            && time.subject === lesson.subject && time.day === lesson.day
            && minutesOf(time.start) < minutesOf(lesson.end)
            && minutesOf(lesson.start) < minutesOf(time.end)));
}

function Action({ title, lesson, disabled, onPress }: {
    title: string;
    lesson: TimetableLesson;
    disabled: boolean;
    onPress: () => void;
}) {
    return (
        <Pressable onPress={onPress} disabled={disabled} accessibilityRole="button"
            accessibilityLabel={`${title}: ${slotText(lesson)}`}
            accessibilityState={{ disabled }}
            style={({ pressed }) => [
                styles.action, disabled && styles.off, pressed && styles.pressed,
            ]}>
            <Text style={styles.actionText}>{title}</Text>
        </Pressable>
    );
}

/**
 * What the teacher can ask of the next timetable about one lesson, and what they asked
 * already. Only the opposite is offered then, the latest wish winning; taking it back is on
 * the screen "my changes".
 */
export function LessonActions({ lesson, adjustments, adjusting, disabled }: {
    lesson: TimetableLesson;
    /** Undefined until it is read: both buttons still work. */
    adjustments: AdjustmentList | undefined;
    adjusting: ReturnType<typeof useAdjust>;
    disabled: boolean;
}) {
    const kept = adjustments !== undefined && isKept(lesson, adjustments);
    const avoided = adjustments !== undefined && isAvoided(lesson, adjustments);
    const { keep, avoid, sendingId, failure } = adjusting;
    const off = disabled || sendingId !== undefined;
    return (
        <>
            {kept && <Text style={styles.mark}>Το κρατάς εδώ.</Text>}
            {avoided && (
                <Text style={styles.mark}>Στο επόμενο πρόγραμμα θα φύγει από αυτή την ώρα.</Text>
            )}
            <View style={styles.row}>
                {!kept && (
                    <Action title="Κράτα το εδώ" lesson={lesson} disabled={off}
                        onPress={() => void keep(lesson)} />
                )}
                {!avoided && (
                    <Action title="Όχι αυτή την ώρα" lesson={lesson} disabled={off}
                        onPress={() => void avoid(lesson)} />
                )}
            </View>
            {failure?.lessonId === lesson.id && <ErrorText>{failure.text}</ErrorText>}
        </>
    );
}

const styles = StyleSheet.create({
    mark: { fontSize: sizes.text, fontWeight: "700", color: colors.text },
    row: { flexDirection: "row", flexWrap: "wrap", gap: 8, paddingTop: 4 },
    action: {
        minHeight: 48, paddingHorizontal: 12, justifyContent: "center", borderWidth: 2,
        borderColor: colors.primary, borderRadius: sizes.radius,
    },
    actionText: { fontSize: sizes.text, fontWeight: "700", color: colors.primary },
    off: { opacity: 0.5 },
    pressed: { opacity: 0.7 },
});
