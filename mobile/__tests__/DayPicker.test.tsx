import { fireEvent, render, screen } from "@testing-library/react-native";

import { Day, TimetableLesson } from "../src/api/types";
import { today } from "../src/clock";
import { firstDay, useShownDay } from "../src/ui/DayPicker";
import { DayLessons } from "../src/ui/TimetableView";

function lesson(id: number, day: Day, start: string): TimetableLesson {
    return { id, day, start: `${start}:00`, end: "21:00:00", subject: "Αρχαία", host: "Άννα",
        region: "Γαλάτσι", students: [{ studentId: 1, fullName: "Άννα", preferenceRank: 1 }] };
}

const TUESDAY = [lesson(1, "TUESDAY", "17:00"), lesson(2, "TUESDAY", "16:00")];
const FRIDAY = lesson(3, "FRIDAY", "19:00");

function Week({ lessons, marks }: { lessons: TimetableLesson[]; marks: Map<number, string> }) {
    return <DayLessons lessons={lessons} marks={marks}
        shown={useShownDay(lessons, "WEDNESDAY")} />;
}

describe("firstDay", () => {
    it("is the given day, or the next one with lessons, past Sunday too", () => {
        expect(firstDay([...TUESDAY, FRIDAY], "TUESDAY")).toBe("TUESDAY");
        expect(firstDay([...TUESDAY, FRIDAY], "WEDNESDAY")).toBe("FRIDAY");
        expect(firstDay(TUESDAY, "SATURDAY")).toBe("TUESDAY");
        expect(firstDay([], "SATURDAY")).toBe("SATURDAY");
    });
});

describe("today", () => {
    afterEach(() => jest.useRealTimers());

    it.each([
        ["2026-09-07T12:00:00", "MONDAY"],
        ["2026-09-13T12:00:00", "SUNDAY"],
    ])("of %s is %s", (now, day) => {
        jest.useFakeTimers({ now: new Date(now) });

        expect(today()).toBe(day);
    });
});

describe("DayLessons", () => {
    it("shows one day at a time, in order of time, and the day that is picked", async () => {
        await render(<Week lessons={[...TUESDAY, FRIDAY]} marks={new Map()} />);
        expect(screen.getByText("19:00–21:00 · Αρχαία")).toBeTruthy();
        expect(screen.queryByText("16:00–21:00 · Αρχαία")).toBeNull();

        await fireEvent.press(screen.getByRole("radio", { name: "Τρίτη, 2 μαθήματα" }));

        expect(screen.getByText("Τρίτη")).toBeTruthy();
        expect(screen.getAllByText(/–21:00 · Αρχαία/).map((title) => title.props.children))
            .toEqual(["16:00–21:00 · Αρχαία", "17:00–21:00 · Αρχαία"]);
    });

    it("tells of a marked lesson on a day that is not shown", async () => {
        await render(<Week lessons={[...TUESDAY, FRIDAY]} marks={new Map([[1, "Αναπλήρωση"]])} />);

        expect(screen.queryByText("Αναπλήρωση")).toBeNull();
        expect(screen.getByRole("radio", { name: "Τρίτη, 2 μαθήματα, με αλλαγή" })).toBeTruthy();
    });

    it("stays on the picked day when other lessons come, even without any", async () => {
        await render(<Week lessons={[...TUESDAY, FRIDAY]} marks={new Map()} />);
        await fireEvent.press(screen.getByRole("radio", { name: "Τρίτη, 2 μαθήματα" }));

        await screen.rerender(<Week lessons={[FRIDAY]} marks={new Map()} />);

        expect(screen.getByText("Τρίτη")).toBeTruthy();
        expect(screen.getByText("Κανένα μάθημα.")).toBeTruthy();
    });
});
