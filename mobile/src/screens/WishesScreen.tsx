import { useRef, useState } from "react";

import { useLoad, useSave } from "../api/hooks";
import { Day, OwnRegion, WishedDays, Wishes } from "../api/types";
import { useSession } from "../auth/session";
import { DAY_NAMES, dayWishText, mostText, regionWishText } from "../texts";
import { DAYS } from "../time";
import { Button, ErrorText, Loading, Notice, Paragraph, Screen } from "../ui/components";
import { Choices, ListRow, ManyChoices, Section, Stepper } from "../ui/inputs";

/** As the server allows, regions and days together. */
const MOST_WISHES = 10;
const MOST_LESSONS = 20;

type Kind = WishedDays | "AT_MOST";

const KINDS: { value: Kind; text: string }[] = [
    { value: "ONLY_ON", text: "Σε μια περιοχή, μόνο κάποιες μέρες" },
    { value: "NOT_ON", text: "Σε μια περιοχή, όχι κάποιες μέρες" },
    { value: "AT_MOST", text: "Λίγα ή κανένα μάθημα μια μέρα" },
];

function dayOptions(days: readonly Day[]) {
    return days.map((day) => ({ value: day, text: DAY_NAMES[day] }));
}

/** The same text for the same wishes, whatever their order. */
function plain({ regions, days }: Wishes): string {
    return [
        ...regions.map(({ regionId, rule, days: on }) => `${regionId} ${rule} ${[...on].sort()}`),
        ...days.map(({ day, atMost }) => `${day} ${atMost}`),
    ].sort().join(";");
}

/** The button of the form, among those of the wishes. */
const ADD = "add";

/** The latest change: which button asked for it, how the wishes should be, what to say then. */
interface Change {
    button: string;
    wanted: Wishes;
    done: string;
}

/**
 * What the teacher would like of every timetable, in ready sentences filled in with taps.
 * Each change is saved at once and replaces all the wishes, so none can start from a list that
 * may be old: after each, made or not, the list is read again, and nothing is offered until
 * it was. A change whose answer was lost counts as made if the list shows it.
 */
export default function WishesScreen() {
    const { call } = useSession();
    const wishes = useLoad<Wishes>("/api/wishes");
    const regions = useLoad<OwnRegion[]>("/api/regions");
    const saving = useSave();
    const [change, setChange] = useState<Change>();
    const [busy, setBusy] = useState(false);
    // False from each change until the wishes were read after it.
    const [fresh, setFresh] = useState(true);
    // A ref, not state: a second press may come before the screen is drawn again.
    const underway = useRef(false);

    async function readAgain() {
        if (await wishes.reload()) {
            setFresh(true);
        }
    }

    async function store(wanted: Change) {
        if (underway.current) {
            return;
        }
        underway.current = true;
        setBusy(true);
        setFresh(false);
        setChange(wanted);
        try {
            const saved = await saving.save(() => call("PUT", "/api/wishes", wanted.wanted));
            // A refused region may have been removed on another phone.
            await Promise.all([readAgain(), saved ? undefined : regions.reload()]);
        } finally {
            underway.current = false;
            setBusy(false);
        }
    }

    function forget() {
        saving.forget();
        setChange(undefined);
    }

    if (wishes.data === undefined || (!fresh && !busy)) {
        return <Loading error={wishes.error} onRetry={() => void readAgain()} />;
    }
    if (regions.data === undefined) {
        return <Loading error={regions.error} onRetry={() => void regions.reload()} />;
    }
    const current = wishes.data;
    const own = regions.data;
    const nameOf = (id: number) => own.find((region) => region.id === id)?.name ?? "Περιοχή";
    const count = current.regions.length + current.days.length;
    const made = !busy && change !== undefined && plain(change.wanted) === plain(current);
    const problem = busy || made || saving.error === undefined ? undefined
        : Object.values(saving.problems)[0] ?? saving.error;
    const row = (button: string, text: string, without: Wishes) => (
        <ListRow key={button} text={text} action="Βγάλε" disabled={busy}
            busy={busy && change?.button === button}
            error={change?.button === button ? problem : undefined}
            onAction={() => void store({
                button, wanted: without, done: "Βγήκε. Δεν θα μετρήσει στο επόμενο πρόγραμμα.",
            })} />
    );
    return (
        <Screen>
            <Paragraph>
                Πες τι θα ήθελες, και το επόμενο πρόγραμμα θα προσπαθήσει να το τηρήσει. Αν δεν
                γίνεται, θα σου πει τι δεν τηρήθηκε.
            </Paragraph>
            <Paragraph>
                Για να γίνει αυτό που θέλεις, κάποιοι μαθητές μπορεί να πάρουν επόμενη επιλογή τους
                στην ώρα. Και όταν δεν χωράνε όλοι, μπορεί να αλλάξει ποιος μένει χωρίς μάθημα.
            </Paragraph>
            <Section title="Τι έχεις ζητήσει">
                {made && <Notice>{change.done}</Notice>}
                {count === 0 && <Paragraph>Τίποτα ακόμα.</Paragraph>}
                {current.regions.map((wish) => row(`region ${wish.regionId}`,
                    regionWishText(nameOf(wish.regionId), wish.rule, wish.days),
                    { ...current, regions: current.regions.filter((it) => it !== wish) }))}
                {current.days.map((wish) => row(wish.day, dayWishText(wish.day, wish.atMost),
                    { ...current, days: current.days.filter((it) => it !== wish) }))}
            </Section>
            {count >= MOST_WISHES
                ? <Paragraph>{`Έφτασες τις ${MOST_WISHES}, που είναι το όριο. Για μια νέα, `
                    + "βγάλε πρώτα μία."}</Paragraph>
                // Empty again whenever the wishes changed.
                : <NewWish key={plain(current)} current={current} regions={own} disabled={busy}
                    busy={busy && change?.button === ADD}
                    error={change?.button === ADD ? problem : undefined} onEdit={forget}
                    onAdd={(wanted) => void store({
                        button: ADD, wanted,
                        done: "Μπήκε. Το επόμενο πρόγραμμα θα προσπαθήσει να το τηρήσει.",
                    })} />}
        </Screen>
    );
}

/**
 * One more wish: which sentence, and then its parts. A region or a day that has a wish is not
 * offered again, as the server takes one for each.
 */
function NewWish({ current, regions, busy, disabled, error, onEdit, onAdd }: {
    current: Wishes;
    regions: OwnRegion[];
    busy: boolean;
    disabled: boolean;
    error: string | undefined;
    /** Called at each edit, to forget what the server said about the previous one. */
    onEdit: () => void;
    onAdd: (wanted: Wishes) => void;
}) {
    const [kind, setKind] = useState<Kind | null>(null);
    const [regionId, setRegionId] = useState<number | null>(null);
    const [days, setDays] = useState<Day[]>([]);
    const [day, setDay] = useState<Day | null>(null);
    const [atMost, setAtMost] = useState(2);
    const freeRegions = regions.filter((region) =>
        !current.regions.some((wish) => wish.regionId === region.id));
    const freeDays = DAYS.filter((it) => !current.days.some((wish) => wish.day === it));

    /** An edit while the wish is being sent would be lost, so it is not taken. */
    function edit<T>(set: (value: T) => void) {
        return (value: T) => {
            if (!disabled) {
                onEdit();
                set(value);
            }
        };
    }

    const choose = edit((chosen: Kind) => {
        if (chosen !== kind) {
            setKind(chosen);
            // "Only on Tuesday" does not mean "not on Tuesday".
            setDays([]);
        }
    });

    /** All the wishes with the new one, once every part of it is chosen. */
    function wanted(): Wishes | undefined {
        if (kind === "AT_MOST") {
            return day === null ? undefined
                : { ...current, days: [...current.days, { day, atMost }] };
        }
        const complete = kind !== null && regionId !== null
            && freeRegions.some((region) => region.id === regionId)
            && days.length > 0 && days.length < DAYS.length;
        return complete
            ? { ...current, regions: [...current.regions, { regionId, rule: kind, days }] }
            : undefined;
    }

    const ready = wanted();
    const aboutRegion = kind !== null && kind !== "AT_MOST";
    const noRegion = aboutRegion && freeRegions.length === 0;
    return (
        <Section title="Νέα προτίμηση">
            <Choices label="Τι θα ήθελες;" options={KINDS} value={kind} onChange={choose} />
            {kind === "AT_MOST" && (
                <>
                    <Choices label="Ποια μέρα;" options={dayOptions(freeDays)} value={day}
                        onChange={edit(setDay)} />
                    <Stepper label="Το πολύ" value={atMost} onChange={edit(setAtMost)} min={0}
                        max={MOST_LESSONS} format={mostText} />
                    {atMost === 0 && (
                        <Paragraph>
                            Για μια μέρα που σίγουρα δεν δουλεύεις, βγάλ&apos; την από το «Οι ώρες
                            μου».
                        </Paragraph>
                    )}
                </>
            )}
            {noRegion && (
                <Paragraph>
                    {regions.length === 0
                        ? "Δεν έχεις βάλει ακόμα περιοχές. Βάλ' τες στο «Οι περιοχές μου»."
                        : "Έχεις ήδη μία για κάθε περιοχή σου. Για να αλλάξεις μία, βγάλ' την "
                            + "πρώτα."}
                </Paragraph>
            )}
            {aboutRegion && !noRegion && (
                <>
                    <Choices label="Ποια περιοχή;" value={regionId} onChange={edit(setRegionId)}
                        options={freeRegions.map(({ id, name }) => ({ value: id, text: name }))} />
                    <ManyChoices options={dayOptions(DAYS)} values={days} onChange={edit(setDays)}
                        label={`Ποιες μέρες ${kind === "ONLY_ON" ? "" : "δεν "}θέλεις εκεί; `
                            + "Μία ή περισσότερες."} />
                    {days.length === DAYS.length && (
                        <Notice>
                            {kind === "ONLY_ON"
                                ? "Και οι επτά μέρες δεν αλλάζουν τίποτα. Βγάλε τουλάχιστον μία."
                                : "Δεν μένει μέρα για αυτή την περιοχή. Βγάλε τουλάχιστον μία."}
                        </Notice>
                    )}
                </>
            )}
            {kind !== null && !noRegion && (
                <>
                    {ready === undefined && days.length < DAYS.length && (
                        <Paragraph>
                            {aboutRegion ? "Διάλεξε περιοχή και μέρες, και πάτα «Πρόσθεσε»."
                                : "Διάλεξε μέρα, και πάτα «Πρόσθεσε»."}
                        </Paragraph>
                    )}
                    {error !== undefined && <ErrorText>{error}</ErrorText>}
                    <Button title="Πρόσθεσε" busy={busy} disabled={disabled || ready === undefined}
                        onPress={() => ready !== undefined && onAdd(ready)} />
                </>
            )}
        </Section>
    );
}
