import { useRef, useState } from "react";
import { Alert } from "react-native";

import { ApiError } from "../api/client";
import { useLoad, useSave } from "../api/hooks";
import { ErrorBody, OwnRegion, Region } from "../api/types";
import { useSession } from "../auth/session";
import { failureText } from "../texts";
import { Button, ErrorText, Field, Loading, Notice, Paragraph, Screen } from "../ui/components";
import { ListRow, RowAction, Section } from "../ui/inputs";
import { RegionMatches } from "../ui/RegionPicker";

const NO_NUMBERS = "Γράψε μόνο το όνομα της περιοχής, χωρίς αριθμούς.";

const ADD_TEXTS = {
    "name DUPLICATE": "Την έχεις ήδη στις περιοχές σου.",
    "name INVALID": NO_NUMBERS,
    "regions TOO_LONG": "Έφτασες τις 40 περιοχές, που είναι το όριο. Βγάλε όσες δεν χρειάζεσαι.",
};

const RENAME_TEXTS = {
    "name DUPLICATE": "Υπάρχει ήδη περιοχή με αυτό το όνομα. Αν δεν είναι στη λίστα σου, "
        + "πρόσθεσέ την στο «Νέα περιοχή».",
    "name INVALID": NO_NUMBERS,
};

/** With more students than this in a region, the rest are only counted. */
const NAMES_SHOWN = 5;

/** Who still needs the region, and what the teacher can do about it. */
function inUseText({ students, school, timetable, openForm }: ErrorBody): string {
    const names = Array.isArray(students) ? students : [];
    const others = names.length - NAMES_SHOWN;
    const reasons: string[] = [];
    if (names.length > 0) {
        reasons.push(`Είναι η περιοχή για: ${names.slice(0, NAMES_SHOWN).join(", ")}`
            + `${others > 0 ? ` και ${others} ακόμα` : ""}. Άλλαξέ την πρώτα στους «Μαθητές».`);
    }
    if (school === true) {
        reasons.push("Είναι η περιοχή του φροντιστηρίου. Άλλαξέ την πρώτα στο «Οι ώρες μου».");
    }
    if (timetable === true) {
        reasons.push("Έχει μάθημα εκεί το πρόγραμμά σου ή μια από τις επιλογές. Φτιάξε πρώτα νέο "
            + "πρόγραμμα και διάλεξέ το.");
    }
    if (openForm === true) {
        reasons.push("Είναι η μόνη που δείχνει η φόρμα των μαθητών. Βάλε πρώτα άλλη περιοχή, ή "
            + "κλείσε τη φόρμα.");
    }
    return `Δεν βγήκε. ${reasons.join(" ")}`;
}

/**
 * The regions the teacher works in: the only ones that students, the school and the travel
 * times can have. After every change, made or not, the list is read again: a change whose
 * answer was lost may still have been made.
 */
export default function RegionsScreen() {
    const { call } = useSession();
    const own = useLoad<OwnRegion[]>("/api/regions");
    // Only suggestions: without them, a ready region is still found by its whole name.
    const ready = useLoad<Region[]>("/api/regions/ready");
    const adding = useSave(ADD_TEXTS);
    const [name, setName] = useState("");
    const [renamed, setRenamed] = useState<number>();
    const [removing, setRemoving] = useState<number>();
    const [refusal, setRefusal] = useState<{ id: number; text: string }>();
    const [notice, setNotice] = useState<string>();
    // Until the list was read again too: every button is off, not only the one pressed.
    const [busy, setBusy] = useState(false);
    // A ref, not state: a second press may come before the screen is drawn again.
    const underway = useRef(false);

    async function oneAtATime(work: () => Promise<void>) {
        if (underway.current) {
            return;
        }
        underway.current = true;
        setBusy(true);
        setRefusal(undefined);
        setNotice(undefined);
        try {
            await work();
            await own.reload();
        } finally {
            underway.current = false;
            setBusy(false);
        }
    }

    const add = (wanted: string) => oneAtATime(async () => {
        if (wanted.trim() === "") {
            return;
        }
        setName(wanted);
        if (await adding.save(() => call("POST", "/api/regions", { name: wanted }))) {
            // Unless the teacher is already typing the next one.
            setName((typed) => (typed === wanted ? "" : typed));
            setNotice(`Μπήκε: ${wanted.trim()}.`);
        }
    });

    const remove = (region: OwnRegion) => oneAtATime(async () => {
        setRemoving(region.id);
        try {
            await call("DELETE", `/api/regions/${region.id}`);
            // There may be room for a new one now.
            adding.forget();
            setNotice(`Βγήκε: ${region.name}.`);
        } catch (failure) {
            const inUse = failure instanceof ApiError && failure.body.code === "REGION_IN_USE";
            setRefusal({
                id: region.id, text: inUse ? inUseText(failure.body) : failureText(failure),
            });
        }
        setRemoving(undefined);
    });

    function askToRemove(region: OwnRegion) {
        Alert.alert(`Να βγει η περιοχή «${region.name}»;`,
            "Μαζί της φεύγουν οι χρόνοι μετακίνησης από και προς αυτή και, αν έχεις, η προτίμησή "
                + "σου για αυτή.", [
                { text: "Όχι", style: "cancel" },
                { text: "Βγάλ' την", style: "destructive", onPress: () => void remove(region) },
            ]);
    }

    // Also when it could not be read again after a change: the old list may no longer be true.
    if (own.data === undefined || (own.error !== undefined && !busy)) {
        return <Loading error={own.error} onRetry={() => void own.reload()} />;
    }
    const ids = new Set(own.data.map((region) => region.id));
    const suggestions = (ready.data ?? []).filter((region) => !ids.has(region.id));
    const addProblem = adding.problems.name ?? adding.problems.regions;
    return (
        <Screen>
            <Paragraph>
                Οι περιοχές που κάνεις μαθήματα. Από αυτές διαλέγουν οι μαθητές στη φόρμα.
            </Paragraph>
            <Section title="Νέα περιοχή" hint="Μόνο το όνομα, π.χ. Σταυρός. Ποτέ διεύθυνση.">
                <Field label="Όνομα περιοχής" value={name} autoCorrect={false}
                    onChangeText={(typed) => {
                        adding.forget();
                        setName(typed);
                    }}
                    returnKeyType="done" onSubmitEditing={() => void add(name)}
                    error={addProblem} />
                <RegionMatches regions={busy ? [] : suggestions} typed={name} action="Πρόσθεσε"
                    onPress={(region) => void add(region.name)} />
                {adding.error !== undefined && addProblem === undefined && (
                    <ErrorText>{adding.error}</ErrorText>
                )}
                <Button title="Πρόσθεσε" onPress={() => void add(name)} busy={adding.saving}
                    disabled={busy || name.trim() === ""} />
            </Section>
            <Section title="Οι περιοχές μου">
                {notice !== undefined && <Notice>{notice}</Notice>}
                {own.data.length === 0 && <Paragraph>Δεν έχεις βάλει ακόμα περιοχές.</Paragraph>}
                {own.data.map((region) => (
                    <ListRow key={region.id} text={region.name} action="Βγάλε"
                        onAction={() => askToRemove(region)} busy={removing === region.id}
                        disabled={busy}
                        error={refusal?.id === region.id ? refusal.text : undefined}>
                        {region.added && renamed !== region.id && (
                            <RowAction text={region.name} action="Διόρθωσε το όνομα"
                                disabled={busy}
                                onAction={() => setRenamed(region.id)} />
                        )}
                        {renamed === region.id && (
                            <Renaming region={region} busy={busy} oneAtATime={oneAtATime}
                                onClose={() => setRenamed(undefined)} onDone={() => {
                                    setRenamed(undefined);
                                    setNotice("Το όνομα άλλαξε.");
                                }} />
                        )}
                    </ListRow>
                ))}
                {refusal !== undefined && !ids.has(refusal.id) && (
                    <Notice>Η περιοχή έχει βγει.</Notice>
                )}
            </Section>
        </Screen>
    );
}

/** The new name of a region the teacher added, under its line. */
function Renaming({ region, busy, oneAtATime, onClose, onDone }: {
    region: OwnRegion;
    busy: boolean;
    oneAtATime: (work: () => Promise<void>) => Promise<void>;
    onClose: () => void;
    onDone: () => void;
}) {
    const { call } = useSession();
    const { saving, problems, error, save, forget } = useSave(RENAME_TEXTS);
    const [name, setName] = useState(region.name);

    const store = () => oneAtATime(async () => {
        if (name.trim() !== ""
            && await save(() => call("PUT", `/api/regions/${region.id}`, { name }))) {
            onDone();
        }
    });

    return (
        <>
            <Field label="Σωστό όνομα" value={name} autoCorrect={false} autoFocus
                onChangeText={(typed) => {
                    forget();
                    setName(typed);
                }}
                returnKeyType="done" onSubmitEditing={() => void store()} error={problems.name} />
            {error !== undefined && problems.name === undefined && <ErrorText>{error}</ErrorText>}
            <Button title="Αποθήκευση" onPress={() => void store()} busy={saving}
                disabled={busy || name.trim() === ""} />
            <Button title="Άκυρο" secondary disabled={busy} onPress={onClose} />
        </>
    );
}
