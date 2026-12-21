import { useState } from "react";
import { View } from "react-native";

import { Day, Window } from "../api/types";
import { problemsOfList, Problems } from "../api/hooks";
import { DAY_NAMES, windowText } from "../texts";
import { DAYS, LAST_MINUTE, minutesOf, timeOf } from "../time";
import { Button, ErrorText, Paragraph } from "./components";
import { Choices, ListRow, Section, Stepper } from "./inputs";

/** The earliest start offered. */
const FIRST_MINUTE = 6 * 60;

/**
 * A list of weekly windows, such as the teacher's hours, with a form to add one. With ranked,
 * the order matters (a student's preferences, the first is the best) and can be changed.
 *
 * @param list the name of the list in the server's problems, such as "work"
 * @param step minutes between the times offered: 30 where lessons go, since they start only
 *        at :00 or :30; 15 for the tutoring school, whose hours are what they are
 */
export function WindowList({ title, hint, windows, onChange, problems, list, ranked = false,
    empty, step = 30 }: {
    title: string;
    hint?: string;
    windows: Window[];
    onChange: (windows: Window[]) => void;
    problems: Problems;
    list: string;
    ranked?: boolean;
    empty: string;
    step?: number;
}) {
    const { ofList, byRow } = problemsOfList(problems, list);
    const [day, setDay] = useState<Day>("MONDAY");
    const [start, setStart] = useState(16 * 60);
    const [end, setEnd] = useState(18 * 60);

    // On the grid of the step: the day ends at 23:45, so by the half hour the last end is 23:30.
    const lastEnd = Math.floor(LAST_MINUTE / step) * step;

    function changeStart(minutes: number) {
        setStart(minutes);
        if (end <= minutes) {
            setEnd(Math.min(lastEnd, minutes + 60));
        }
    }

    function moveUp(index: number) {
        const moved = [...windows];
        const above = moved[index - 1];
        const current = moved[index];
        if (above !== undefined && current !== undefined) {
            moved[index - 1] = current;
            moved[index] = above;
            onChange(moved);
        }
    }

    return (
        <Section title={title} hint={hint}>
            {windows.length === 0 && <Paragraph>{empty}</Paragraph>}
            {windows.map((window, index) => (
                <ListRow key={`${window.day}-${window.start}-${index}`}
                    text={ranked ? `${index + 1}. ${windowText(window)}` : windowText(window)}
                    action="Βγάλε" onAction={() => onChange(windows.filter((_, i) => i !== index))}
                    error={byRow[index]}>
                    {ranked && index > 0 && (
                        <Button title="Πιο πάνω" secondary onPress={() => moveUp(index)} />
                    )}
                </ListRow>
            ))}
            {ofList !== undefined && <ErrorText>{ofList}</ErrorText>}
            <View style={{ gap: 12 }}>
                <Choices label="Μέρα" value={day} onChange={setDay}
                    options={DAYS.map((value) => ({ value, text: DAY_NAMES[value] }))} />
                <Stepper label="Από" value={start} onChange={changeStart} min={FIRST_MINUTE}
                    max={lastEnd - step} step={step} format={timeOf} />
                <Stepper label="Έως" value={end} onChange={setEnd} min={start + step}
                    max={lastEnd} step={step} format={timeOf} />
                <Button title="Πρόσθεσε αυτή την ώρα" secondary onPress={() => onChange([
                    ...windows, { day, start: timeOf(start), end: timeOf(end) },
                ])} />
            </View>
        </Section>
    );
}

/** Whether two lists hold the same windows in the same order, whatever their seconds. */
export function sameWindows(a: Window[], b: Window[]): boolean {
    return a.length === b.length && a.every((window, i) => {
        const other = b[i];
        return other !== undefined && window.day === other.day
            && minutesOf(window.start) === minutesOf(other.start)
            && minutesOf(window.end) === minutesOf(other.end);
    });
}
