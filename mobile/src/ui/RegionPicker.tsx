import { useState } from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";

import { Region } from "../api/types";
import { ErrorText, Field } from "./components";
import { colors, sizes } from "./theme";

/** At most this many matches at once: the list of Athens is long. */
const SHOWN = 6;

/** Greek letters without accents and in lower case, so "γαλατσι" finds "Γαλάτσι". */
function plain(text: string): string {
    return text.normalize("NFD").replace(/\p{M}/gu, "").toLocaleLowerCase("el");
}

/** The student's or the school's region: type a few letters, then tap it. */
export function RegionPicker({ label, regions, value, onChange, error }: {
    label: string;
    regions: Region[];
    value: number | null;
    onChange: (regionId: number) => void;
    error?: string;
}) {
    const [search, setSearch] = useState("");
    const chosen = regions.find((region) => region.id === value);
    const typed = plain(search.trim());
    const matches = typed === ""
        ? []
        : regions.filter((region) => plain(region.name).includes(typed)).slice(0, SHOWN);

    return (
        <View style={styles.box}>
            <Text style={styles.chosen}>
                {chosen === undefined ? `${label}: δεν έχει διαλεχτεί` : `${label}: ${chosen.name}`}
            </Text>
            <Field label={chosen === undefined ? "Γράψε την περιοχή" : "Άλλη περιοχή"}
                value={search} onChangeText={setSearch} autoCorrect={false} />
            {matches.map((region) => (
                <Pressable key={region.id} accessibilityRole="button"
                    accessibilityLabel={`Διάλεξε ${region.name}`}
                    onPress={() => {
                        onChange(region.id);
                        setSearch("");
                    }}
                    style={({ pressed }) => [styles.match, pressed && styles.pressed]}>
                    <Text style={styles.matchText}>{region.name}</Text>
                </Pressable>
            ))}
            {typed !== "" && matches.length === 0 && (
                <Text style={styles.chosen}>Καμία περιοχή δεν ταιριάζει.</Text>
            )}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
        </View>
    );
}

const styles = StyleSheet.create({
    box: { gap: 8 },
    chosen: { fontSize: sizes.text, color: colors.text, fontWeight: "600" },
    match: {
        minHeight: 48, justifyContent: "center", paddingHorizontal: 14,
        borderRadius: sizes.radius, backgroundColor: "#ffffff", borderWidth: 1,
        borderColor: colors.border,
    },
    pressed: { opacity: 0.7 },
    matchText: { fontSize: sizes.text, color: colors.text },
});
