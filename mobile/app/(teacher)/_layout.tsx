import { Stack } from "expo-router";

import { colors, sizes } from "../../src/ui/theme";

/** The teacher's screens, each with a title and a way back. */
export default function TeacherLayout() {
    return (
        <Stack screenOptions={{
            headerStyle: { backgroundColor: colors.background },
            headerTintColor: colors.text,
            headerTitleStyle: { fontSize: sizes.text + 2 },
            headerBackTitle: "Πίσω",
            contentStyle: { backgroundColor: colors.background },
        }}>
            <Stack.Screen name="index" options={{ title: "Πρόγραμμα ιδιαιτέρων" }} />
            <Stack.Screen name="schedule" options={{ title: "Πρόγραμμα" }} />
            <Stack.Screen name="setup" options={{ title: "Ώρες και μαθήματα" }} />
            <Stack.Screen name="account" options={{ title: "Λογαριασμός" }} />
            <Stack.Screen name="week" options={{ title: "Οι ώρες μου" }} />
            <Stack.Screen name="regions" options={{ title: "Οι περιοχές μου" }} />
            <Stack.Screen name="durations" options={{ title: "Διάρκεια μαθημάτων" }} />
            <Stack.Screen name="subjects" options={{ title: "Μαθήματα" }} />
            <Stack.Screen name="travel" options={{ title: "Χρόνοι μετακίνησης" }} />
            <Stack.Screen name="wishes" options={{ title: "Οι προτιμήσεις μου" }} />
            <Stack.Screen name="students/index" options={{ title: "Μαθητές" }} />
            <Stack.Screen name="students/[id]" options={{ title: "Μαθητής" }} />
            <Stack.Screen name="students/delete" options={{ title: "Σβήσε μαθητές" }} />
            <Stack.Screen name="build" options={{ title: "Επιλογές προγράμματος" }} />
            <Stack.Screen name="adjustments" options={{ title: "Οι αλλαγές μου" }} />
            <Stack.Screen name="timetable" options={{ title: "Το πρόγραμμά μου" }} />
            <Stack.Screen name="hours-emails" options={{ title: "Ώρες στους μαθητές" }} />
            <Stack.Screen name="cancellations" options={{ title: "Ακυρώσεις" }} />
            <Stack.Screen name="week-emails" options={{ title: "Αλλαγές στους μαθητές" }} />
            <Stack.Screen name="form-link" options={{ title: "Φόρμα για μαθητές" }} />
        </Stack>
    );
}
