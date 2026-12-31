import { useState } from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";

import { Day, TimetableLesson } from "../api/types";
import { DAY_NAMES, lessonsText } from "../texts";
import { DAYS } from "../time";
import { colors, sizes } from "./theme";

/** The day whose lessons are shown, and how the teacher picks another. */
export interface ShownDay {
    day: Day;
    pick: (day: Day) => void;
    /** While the server is asked about a lesson: its answer goes beside that lesson. */
    disabled?: boolean;
}

/** This day if it has lessons, else the next one that does; after Sunday comes Monday. */
export function firstDay(lessons: TimetableLesson[], from: Day): Day {
    const start = DAYS.indexOf(from);
    const inOrder = [...DAYS.slice(start), ...DAYS.slice(0, start)];
    return inOrder.find((day) => lessons.some((lesson) => lesson.day === day)) ?? from;
}

/**
 * Shows the first day with lessons, counting from the given one, until the teacher picks a
 * day. A picked day stays, also when other lessons come, such as to compare two timetables.
 */
export function useShownDay(lessons: TimetableLesson[], from: Day): ShownDay {
    const [picked, pick] = useState<Day>();
    return { day: picked ?? firstDay(lessons, from), pick };
}

/**
 * The days of the week with how many lessons each has. A day with a lesson in marked stands
 * out, or the teacher would not know to look there.
 */
export function DayPicker({ lessons, marked, shown }: {
    lessons: TimetableLesson[];
    marked: Set<number>;
    shown: ShownDay;
}) {
    return (
        <View style={styles.days} accessibilityRole="radiogroup" accessibilityLabel="Μέρα">
            {DAYS.map((day) => {
                const ofDay = lessons.filter((lesson) => lesson.day === day);
                const stands = ofDay.some((lesson) => marked.has(lesson.id));
                const chosen = day === shown.day;
                const color = chosen && styles.chosenText;
                return (
                    <Pressable key={day} onPress={() => shown.pick(day)}
                        disabled={shown.disabled} accessibilityRole="radio"
                        accessibilityState={{ checked: chosen, disabled: shown.disabled }}
                        accessibilityLabel={`${DAY_NAMES[day]}, `
                            + (ofDay.length === 0 ? "κανένα μάθημα" : lessonsText(ofDay.length))
                            + (stands ? ", με αλλαγή" : "")}
                        style={[styles.day, stands && styles.marked, chosen && styles.chosen]}>
                        <Text style={[styles.name, color]}>{DAY_NAMES[day].slice(0, 3)}</Text>
                        <Text style={[styles.count, color]}>
                            {(ofDay.length === 0 ? "–" : String(ofDay.length))
                                + (stands ? " !" : "")}
                        </Text>
                    </Pressable>
                );
            })}
        </View>
    );
}

const styles = StyleSheet.create({
    // Seven fit in a row of the smallest phone, narrower than other buttons but as tall; with
    // larger type they wrap instead of being cut.
    days: { flexDirection: "row", flexWrap: "wrap", gap: 3 },
    day: {
        minWidth: 34, minHeight: sizes.touch, flexGrow: 1, alignItems: "center",
        justifyContent: "center", borderWidth: 1, borderColor: colors.border,
        borderRadius: sizes.radius, backgroundColor: "#ffffff",
    },
    marked: { backgroundColor: colors.accent, borderColor: colors.primary },
    chosen: { backgroundColor: colors.primary, borderColor: colors.primary },
    name: { fontSize: sizes.text - 2, fontWeight: "700", color: colors.text },
    count: { fontSize: sizes.text - 2, color: colors.text },
    chosenText: { color: colors.onPrimary },
});
