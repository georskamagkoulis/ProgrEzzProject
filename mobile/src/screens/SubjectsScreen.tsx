import { useState } from "react";
import { Alert } from "react-native";

import { ApiError } from "../api/client";
import { useLoad, useSave } from "../api/hooks";
import { Subject } from "../api/types";
import { useSession } from "../auth/session";
import { Button, ErrorText, Field, Loading, Paragraph, Screen } from "../ui/components";
import { ListRow, Section } from "../ui/inputs";

/** What a refused deletion means: SUBJECT_IN_USE says how many students take the subject. */
function inUseText(error: unknown): string | undefined {
    if (error instanceof ApiError && error.body.code === "SUBJECT_IN_USE") {
        const students = Number(error.body.students ?? 0);
        return students === 1
            ? "Το παίρνει ένας μαθητής. Βγάλ' το πρώτα από τα μαθήματά του."
            : `Το παίρνουν ${students} μαθητές. Βγάλ' το πρώτα από τα μαθήματά τους.`;
    }
    return undefined;
}

/** The subjects the teacher teaches, which students choose from in the form. */
export default function SubjectsScreen() {
    const { call } = useSession();
    const subjects = useLoad<Subject[]>("/api/subjects");
    const adding = useSave();
    const [name, setName] = useState("");
    const [deleteError, setDeleteError] = useState<string>();

    async function add() {
        // The keyboard's key and the button may both fire before "busy" shows.
        if (adding.saving || name.trim() === "") {
            return;
        }
        if (await adding.save(() => call("POST", "/api/subjects", { name }))) {
            setName("");
            await subjects.reload();
        }
    }

    async function remove(subject: Subject) {
        setDeleteError(undefined);
        try {
            await call("DELETE", `/api/subjects/${subject.id}`);
            // There may be room for a new one now.
            adding.forget();
            await subjects.reload();
        } catch (failure) {
            setDeleteError(inUseText(failure) ?? "Δεν σβήστηκε. Δοκίμασε ξανά.");
        }
    }

    function askToRemove(subject: Subject) {
        Alert.alert(`Να σβηστεί το μάθημα «${subject.name}»;`, undefined, [
            { text: "Όχι", style: "cancel" },
            { text: "Σβήσ' το", style: "destructive", onPress: () => void remove(subject) },
        ]);
    }

    if (subjects.data === undefined) {
        return <Loading error={subjects.error} onRetry={() => void subjects.reload()} />;
    }
    return (
        <Screen>
            <Section title="Τα μαθήματά μου">
                {subjects.data.length === 0 && <Paragraph>Δεν έχεις βάλει ακόμα μαθήματα.</Paragraph>}
                {subjects.data.map((subject) => (
                    <ListRow key={subject.id} text={subject.name} action="Σβήσε"
                        onAction={() => askToRemove(subject)} />
                ))}
                {deleteError !== undefined && <ErrorText>{deleteError}</ErrorText>}
            </Section>
            <Section title="Νέο μάθημα" hint="Π.χ. Μαθηματικά, Αρχαία, Φυσική.">
                <Field label="Όνομα μαθήματος" value={name} onChangeText={setName}
                    returnKeyType="done" onSubmitEditing={() => void add()}
                    error={adding.problems.name ?? adding.problems.subjects} />
                {adding.error !== undefined && adding.problems.name === undefined
                    && adding.problems.subjects === undefined && (
                    <ErrorText>{adding.error}</ErrorText>
                )}
                <Button title="Πρόσθεσε" onPress={() => void add()} busy={adding.saving}
                    disabled={name.trim() === ""} />
            </Section>
        </Screen>
    );
}
