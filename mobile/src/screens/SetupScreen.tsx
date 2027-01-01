import { router } from "expo-router";

import { Card, Screen } from "../ui/components";

/** What a teacher sets up once and rarely changes, each on its own screen. */
export default function SetupScreen() {
    return (
        <Screen>
            <Card title="Οι περιοχές μου" details="Πού κάνεις μαθήματα"
                onPress={() => router.push("/regions")} />
            <Card title="Οι ώρες μου" details="Πότε κάνεις ιδιαίτερα, και το φροντιστήριο"
                onPress={() => router.push("/week")} />
            <Card title="Μαθήματα" details="Τι διδάσκεις"
                onPress={() => router.push("/subjects")} />
            <Card title="Διάρκεια μαθημάτων" details="Πόσο κρατά με έναν μαθητή ή με ομάδα"
                onPress={() => router.push("/durations")} />
            <Card title="Χρόνοι μετακίνησης" details="Από περιοχή σε περιοχή"
                onPress={() => router.push("/travel")} />
            <Card title="Οι προτιμήσεις μου" details="Τι θα ήθελες από κάθε πρόγραμμα"
                onPress={() => router.push("/wishes")} />
        </Screen>
    );
}
