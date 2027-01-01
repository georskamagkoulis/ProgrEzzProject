import { router } from "expo-router";
import { StyleSheet, Text, View } from "react-native";

import { Timetable } from "../api/types";
import { dayWishText, lessonsText, regionWishText, slotText } from "../texts";
import { Button } from "./components";
import { colors, sizes } from "./theme";

/**
 * The teacher's wishes that a timetable does not keep, each with the lessons it is about.
 * Nothing when it keeps them all. It does not say why: the wishes may be newer than the
 * timetable, which ChangesNotice tells.
 */
export function WishesNotice({ timetable }: { timetable: Timetable }) {
    const { regions, days } = timetable.wishesNotKept;
    if (regions.length + days.length === 0) {
        return null;
    }
    return (
        <>
            <View style={styles.box} accessible accessibilityRole="summary">
                <Text style={styles.title}>Προτιμήσεις σου που δεν τηρεί αυτό το πρόγραμμα</Text>
                {regions.map((wish) => (
                    <View key={wish.region}>
                        <Text style={styles.wish}>
                            {regionWishText(wish.region, wish.rule, wish.days)}
                        </Text>
                        {timetable.lessons.filter(({ id }) => wish.lessonIds.includes(id))
                            .map((lesson) => (
                                <Text key={lesson.id} style={styles.text}>{slotText(lesson)}</Text>
                            ))}
                    </View>
                ))}
                {days.map((wish) => (
                    <View key={wish.day}>
                        <Text style={styles.wish}>{dayWishText(wish.day, wish.atMost)}</Text>
                        <Text style={styles.text}>
                            {`Έχει ${lessonsText(wish.lessonIds.length)}.`}
                        </Text>
                    </View>
                ))}
            </View>
            {/* Outside the box, which a screen reader reads as one. */}
            <Button title="Οι προτιμήσεις μου" secondary onPress={() => router.push("/wishes")} />
        </>
    );
}

const styles = StyleSheet.create({
    box: {
        borderWidth: 2, borderColor: colors.border, borderRadius: sizes.radius, padding: 12,
        gap: 6,
    },
    title: { fontSize: sizes.text, fontWeight: "700", color: colors.text },
    wish: { fontSize: sizes.text, fontWeight: "600", color: colors.text },
    text: { fontSize: sizes.text, color: colors.text },
});
