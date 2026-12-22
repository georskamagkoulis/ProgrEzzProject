import { StyleSheet, Text, View } from "react-native";

import { Day, Timetable, TimetableLesson } from "../api/types";
import { DAY_NAMES, lessonsText } from "../texts";
import { DAYS, minutesOf, timeOf } from "../time";
import { Paragraph } from "./components";
import { Section } from "./inputs";
import { colors, sizes } from "./theme";

/** The lessons of each day that has any, Monday first, each day in order of time. */
export function lessonsByDay(lessons: TimetableLesson[]): [Day, TimetableLesson[]][] {
    return DAYS
        .map((day): [Day, TimetableLesson[]] => [day, lessons
            .filter((lesson) => lesson.day === day)
            .sort((a, b) => minutesOf(a.start) - minutesOf(b.start))])
        .filter(([, ofDay]) => ofDay.length > 0);
}

/** "16:00–17:00 · Αρχαία". */
export function lessonTitle(lesson: TimetableLesson): string {
    return `${timeOf(minutesOf(lesson.start))}–${timeOf(minutesOf(lesson.end))} · `
        + lesson.subject;
}

function LessonCard({ lesson }: { lesson: TimetableLesson }) {
    return (
        <View style={styles.card} accessible>
            <Text style={styles.cardTitle}>{lessonTitle(lesson)}</Text>
            <Text style={styles.text}>
                {lesson.students.map((seat) => seat.fullName).join(", ")}
            </Text>
            <Text style={styles.muted}>{`Στο σπίτι: ${lesson.host}, ${lesson.region}`}</Text>
        </View>
    );
}

/** A whole timetable: a list that scrolls, a heading per day, and what did not fit. */
export function TimetableView({ timetable }: { timetable: Timetable }) {
    const days = lessonsByDay(timetable.lessons);
    return (
        <>
            {days.length === 0 && <Paragraph>Το πρόγραμμα δεν έχει μαθήματα.</Paragraph>}
            {days.map(([day, lessons]) => (
                <Section key={day} title={DAY_NAMES[day]}>
                    {lessons.map((lesson) => <LessonCard key={lesson.id} lesson={lesson} />)}
                </Section>
            ))}
            {timetable.gaps.length > 0 && (
                <Section title="Δεν χώρεσαν"
                    hint="Δεν βρέθηκε ώρα μέσα στις προτιμήσεις τους.">
                    {timetable.gaps.map((gap) => (
                        <Text key={`${gap.studentId} ${gap.subject}`} style={styles.text}>
                            {`${gap.fullName}: ${gap.subject}, ${lessonsText(gap.missingLessons)}`}
                        </Text>
                    ))}
                </Section>
            )}
        </>
    );
}

const styles = StyleSheet.create({
    card: {
        borderWidth: 1, borderColor: colors.border, borderRadius: sizes.radius, padding: 12,
        gap: 4,
    },
    cardTitle: { fontSize: sizes.text + 2, fontWeight: "700", color: colors.text },
    text: { fontSize: sizes.text, color: colors.text },
    muted: { fontSize: sizes.text, color: colors.muted },
});
