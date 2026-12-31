import { useState } from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";

import { Region } from "../api/types";
import { ErrorText, Field } from "./components";
import { colors, sizes } from "./theme";

/** At most this many matches at once: a list may be long. */
const SHOWN = 6;

/** Greek letters without accents and in lower case, so "γαλατσι" finds "Γαλάτσι". */
function plain(text: string): string {
    return text.normalize("NFD").replace(/\p{M}/gu, "").toLocaleLowerCase("el");
}

/** The regions with the typed letters in their name; none before anything is typed. */
function matching<R extends Region>(regions: R[], typed: string): R[] {
    const letters = plain(typed.trim());
    return letters === "" ? []
        : regions.filter((region) => plain(region.name).includes(letters)).slice(0, SHOWN);
}

/** The regions that match what is typed in a field above, each a button. */
export function RegionMatches({ regions, typed, action, onPress }: {
    regions: Region[];
    typed: string;
    /** What a press does, for the screen reader, such as "Διάλεξε". */
    action: string;
    onPress: (region: Region) => void;
}) {
    return matching(regions, typed).map((region) => (
        <Pressable key={region.id} accessibilityRole="button"
            accessibilityLabel={`${action} ${region.name}`} onPress={() => onPress(region)}
            style={({ pressed }) => [styles.match, pressed && styles.pressed]}>
            <Text style={styles.matchText}>{region.name}</Text>
        </Pressable>
    ));
}

/** The student's or the school's region, of the teacher's own: type a few letters, then tap. */
export function RegionPicker({ label, regions, value, onChange, error }: {
    label: string;
    regions: Region[];
    value: number | null;
    onChange: (regionId: number) => void;
    error?: string;
}) {
    const [search, setSearch] = useState("");
    const chosen = regions.find((region) => region.id === value);
    const noMatch = search.trim() !== "" && matching(regions, search).length === 0;

    return (
        <View style={styles.box}>
            <Text style={styles.chosen}>
                {chosen === undefined ? `${label}: δεν έχει διαλεχτεί` : `${label}: ${chosen.name}`}
            </Text>
            {regions.length > 0 && (
                <Field label={chosen === undefined ? "Γράψε την περιοχή" : "Άλλη περιοχή"}
                    value={search} onChangeText={setSearch} autoCorrect={false} />
            )}
            <RegionMatches regions={regions} typed={search} action="Διάλεξε"
                onPress={(region) => {
                    onChange(region.id);
                    setSearch("");
                }} />
            {(noMatch || regions.length === 0) && (
                <Text style={styles.help}>
                    {regions.length === 0 ? "Δεν έχεις βάλει ακόμα περιοχές. Βάλ' τες"
                        : "Δεν είναι στις περιοχές σου. Πρόσθεσέ την"}
                    {" από την αρχική: «Ώρες και μαθήματα», «Οι περιοχές μου». Όσα έγραψες "
                        + "εδώ χάνονται, αν φύγεις χωρίς αποθήκευση."}
                </Text>
            )}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
        </View>
    );
}

const styles = StyleSheet.create({
    box: { gap: 8 },
    chosen: { fontSize: sizes.text, color: colors.text, fontWeight: "600" },
    help: { fontSize: sizes.text, color: colors.text },
    match: {
        minHeight: 48, justifyContent: "center", paddingHorizontal: 14,
        borderRadius: sizes.radius, backgroundColor: "#ffffff", borderWidth: 1,
        borderColor: colors.border,
    },
    pressed: { opacity: 0.7 },
    matchText: { fontSize: sizes.text, color: colors.text },
});
