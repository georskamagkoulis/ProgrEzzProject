import { StyleSheet, Text, View } from "react-native";

import { Timetable } from "../api/types";
import { changeText } from "../texts";
import { colors, sizes } from "./theme";

/** The sentence about a timetable that needs rebuilding: a deletion took lessons out of it. */
export const NEEDS_REBUILD_TEXT = "Σβήστηκαν μαθητές ή μαθήματα μετά το πρόγραμμα, άρα από αυτό "
    + "λείπουν μαθήματα. Καλό είναι να φτιάξεις νέο πρόγραμμα.";

/** Whether there is anything to tell about how the data changed since the timetable. */
export function hasNews(timetable: Timetable): boolean {
    return timetable.needsRebuild || timetable.changes.length > 0;
}

/**
 * A gentle box above a timetable: what changed since it was built, and that it still holds,
 * unless lessons are missing from it. Nothing when nothing changed.
 */
export function ChangesNotice({ timetable }: { timetable: Timetable }) {
    if (!hasNews(timetable)) {
        return null;
    }
    return (
        <View style={styles.box} accessible accessibilityRole="summary">
            <Text style={styles.title}>Άλλαξαν στοιχεία μετά το πρόγραμμα</Text>
            {timetable.needsRebuild && <Text style={styles.text}>{NEEDS_REBUILD_TEXT}</Text>}
            {timetable.changes.map((change) => (
                <Text key={change.reason} style={styles.text}>{changeText(change)}</Text>
            ))}
            {!timetable.needsRebuild && (
                <Text style={styles.text}>
                    Το πρόγραμμα ισχύει όπως είναι. Αν θέλεις να τα λάβει υπόψη, φτιάξε νέο.
                </Text>
            )}
        </View>
    );
}

const styles = StyleSheet.create({
    box: {
        backgroundColor: colors.accent, borderRadius: sizes.radius, padding: 12, gap: 6,
    },
    title: { fontSize: sizes.text, fontWeight: "700", color: colors.text },
    text: { fontSize: sizes.text, color: colors.text },
});
