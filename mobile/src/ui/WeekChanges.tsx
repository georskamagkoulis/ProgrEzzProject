import { StyleSheet, Text, View } from "react-native";

import { LessonChange, TimetableLesson } from "../api/types";
import { datedSlotText } from "../texts";
import { Section } from "./inputs";
import { colors, sizes } from "./theme";

/** "Αρχαία · Άννα, Νίκος": the lesson by who has to know. */
export function whoText(lesson: TimetableLesson): string {
    return `${lesson.subject} · ${lesson.students.map((seat) => seat.fullName).join(", ")}`;
}

/** Lessons at another time in one week, each with whom to tell and both times. */
export function ChangeList({ title, weekStart, changes }: {
    title: string;
    weekStart: string;
    changes: LessonChange[];
}) {
    if (changes.length === 0) {
        return null;
    }
    return (
        <Section title={title}>
            {changes.map(({ lesson, day, start, end }) => (
                <View key={lesson.id} style={styles.change} accessible>
                    <Text style={styles.who}>{whoText(lesson)}</Text>
                    <Text style={styles.text}>{`Από: ${datedSlotText(weekStart, lesson)}`}</Text>
                    <Text style={styles.text}>
                        {`Σε: ${datedSlotText(weekStart, { day, start, end })}`}
                    </Text>
                </View>
            ))}
        </Section>
    );
}

/** Lessons that do not take place in one week, each with whom to tell. */
export function NotHeldList({ title, hint, weekStart, lessons }: {
    title: string;
    hint?: string;
    weekStart: string;
    lessons: TimetableLesson[];
}) {
    if (lessons.length === 0) {
        return null;
    }
    return (
        <Section title={title} hint={hint}>
            {lessons.map((lesson) => (
                <View key={lesson.id} style={styles.change} accessible>
                    <Text style={styles.who}>{whoText(lesson)}</Text>
                    <Text style={styles.text}>{datedSlotText(weekStart, lesson)}</Text>
                </View>
            ))}
        </Section>
    );
}

const styles = StyleSheet.create({
    change: { gap: 4 },
    who: { fontSize: sizes.text, fontWeight: "700", color: colors.text },
    text: { fontSize: sizes.text, color: colors.text },
});
