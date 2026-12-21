import { router } from "expo-router";
import { useState } from "react";

import { useLoad, useSave } from "../api/hooks";
import { Durations } from "../api/types";
import { useSession } from "../auth/session";
import { Button, ErrorText, Loading, Paragraph, Screen } from "../ui/components";
import { Section, Stepper } from "../ui/inputs";

const LARGEST_GROUP = 6;
const DEFAULT_MINUTES = 60;

/** Lessons last a whole number of quarter hours, as the server and the engine expect. */
function minutesText(minutes: number): string {
    return `${minutes} λεπτά`;
}

/**
 * How long a lesson lasts, by how many students sit in it: 1 is a lesson alone. Groups go up
 * to some size with no gaps, which the server also requires.
 */
export default function DurationsScreen() {
    const durations = useLoad<Durations>("/api/durations");
    if (durations.data === undefined) {
        return <Loading error={durations.error} onRetry={() => void durations.reload()} />;
    }
    return <DurationsEditor saved={durations.data} />;
}

function DurationsEditor({ saved }: { saved: Durations }) {
    const { call } = useSession();
    const { saving, problems, error, save, forget } = useSave();
    const [minutesBySize, setMinutesBySize] = useState<number[]>(() => {
        const sorted = [...saved.durations].sort((a, b) => a.groupSize - b.groupSize);
        return sorted.length === 0 ? [DEFAULT_MINUTES] : sorted.map((it) => it.minutes);
    });

    function setLargest(size: number) {
        forget();
        setMinutesBySize((current) => Array.from({ length: size },
            (_, i) => current[i] ?? current[current.length - 1] ?? DEFAULT_MINUTES));
    }

    function setMinutes(index: number, minutes: number) {
        forget();
        setMinutesBySize((current) => current.map((old, i) => (i === index ? minutes : old)));
    }

    async function store() {
        const durations = minutesBySize.map((minutes, i) => ({ groupSize: i + 1, minutes }));
        if (await save(() => call("PUT", "/api/durations", { durations }))) {
            router.back();
        }
    }

    const listProblem = problems.durations;
    return (
        <Screen>
            <Paragraph>
                Πόσο κρατά ένα μάθημα, ανάλογα με το πόσοι μαθητές είναι μαζί.
            </Paragraph>
            <Stepper label="Μέχρι πόσοι μαθητές σε ομάδα" value={minutesBySize.length}
                onChange={setLargest} min={1} max={LARGEST_GROUP}
                format={(size) => (size === 1 ? "Μόνο ατομικά" : `${size} μαθητές`)} />
            {minutesBySize.map((minutes, i) => (
                <Section key={i} title={i === 0 ? "Ατομικό μάθημα" : `Ομάδα ${i + 1} μαθητών`}>
                    <Stepper label="Διάρκεια" value={minutes} min={15} max={240} step={15}
                        onChange={(value) => setMinutes(i, value)} format={minutesText} />
                    {problems[`durations[${i}].minutes`] !== undefined && (
                        <ErrorText>{problems[`durations[${i}].minutes`] ?? ""}</ErrorText>
                    )}
                </Section>
            ))}
            {listProblem !== undefined && <ErrorText>{listProblem}</ErrorText>}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            <Button title="Αποθήκευση" onPress={() => void store()} busy={saving} />
        </Screen>
    );
}
