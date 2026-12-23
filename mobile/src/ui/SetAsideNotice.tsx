import { StyleSheet, Text, View } from "react-native";

import { LockedLesson, SetAsideLock } from "../api/types";
import { lockText, setAsideText } from "../texts";
import { colors, sizes } from "./theme";

/**
 * The lessons the teacher asked to keep that this build could not, each with why. Nothing when
 * it kept them all.
 */
export function SetAsideNotice({ setAside, locks }: {
    setAside: SetAsideLock[];
    /** All the teacher's locks, to name the newer one that won; empty until they are read. */
    locks: LockedLesson[];
}) {
    if (setAside.length === 0) {
        return null;
    }
    return (
        <View style={styles.box} accessible accessibilityRole="summary">
            <Text style={styles.title}>Δεν έμειναν όλα όσα ήθελες να κρατήσεις</Text>
            {setAside.map(({ lock, reason, conflictsWithLockIds }) => (
                <View key={lock.id}>
                    <Text style={styles.lesson}>{lockText(lock)}</Text>
                    <Text style={styles.text}>
                        {setAsideText(reason,
                            locks.find(({ id }) => conflictsWithLockIds.includes(id)))}
                    </Text>
                </View>
            ))}
            <Text style={styles.text}>
                Θα τα ξαναδοκιμάσει κάθε νέο πρόγραμμα, μέχρι να τα βγάλεις από το «Οι αλλαγές
                μου».
            </Text>
        </View>
    );
}

const styles = StyleSheet.create({
    box: {
        backgroundColor: colors.accent, borderRadius: sizes.radius, padding: 12, gap: 6,
    },
    title: { fontSize: sizes.text, fontWeight: "700", color: colors.text },
    lesson: { fontSize: sizes.text, fontWeight: "600", color: colors.text },
    text: { fontSize: sizes.text, color: colors.text },
});
