import { router } from "expo-router";

import { Outcome } from "../api/useSendNews";
import { Button, ErrorText, Notice, Screen } from "./components";
import { ListRow, Section } from "./inputs";

/** What became of the last press, if there was one. */
export function OutcomeText({ outcome }: { outcome: Outcome | undefined }) {
    if (outcome === undefined) {
        return null;
    }
    return outcome.failed ? <ErrorText>{outcome.text}</ErrorText> : <Notice>{outcome.text}</Notice>;
}

/** In place of a list that could not be read again after a press. */
export function UnreadList({ outcome, error, onRetry }: {
    outcome: Outcome | undefined;
    error: string | undefined;
    onRetry: () => void;
}) {
    return (
        <Screen>
            <OutcomeText outcome={outcome} />
            <ErrorText>{error ?? "Δεν μπόρεσα να ξαναδιαβάσω τη λίστα."}</ErrorText>
            <Button title="Δοκίμασε ξανά" onPress={onRetry} />
        </Screen>
    );
}

/** The students who get no email until they confirm their address: the teacher tells them. */
export function Unconfirmed({ what, students }: {
    /** What the teacher has to tell them, such as "την ώρα τους". */
    what: string;
    students: { id: number; text: string }[];
}) {
    if (students.length === 0) {
        return null;
    }
    return (
        <Section title="Δεν θα πάρουν email"
            hint={`Δεν έχουν επιβεβαιώσει το email τους. Πες τους εσύ ${what}, ή άνοιξέ τους και `
                + "στείλε τους ξανά το link."}>
            {students.map(({ id, text }) => (
                <ListRow key={id} text={text} action="Άνοιξε"
                    onAction={() => router.push({
                        pathname: "/students/[id]", params: { id: String(id) },
                    })} />
            ))}
        </Section>
    );
}
