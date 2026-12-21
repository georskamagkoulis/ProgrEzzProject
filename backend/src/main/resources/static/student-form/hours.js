/**
 * Weekly windows of time as the page works with them: {day, start, end}, in minutes from
 * midnight. The server has the last word on every rule here; the page only offers hours that
 * should pass.
 */

const HALF_HOUR = 30;

/** "17:30:00" or "17:30" to minutes. */
export function toMinutes(time) {
    const [hours, minutes] = time.split(":").map(Number);
    return hours * 60 + minutes;
}

export function toText(minutes) {
    const pad = (number) => String(number).padStart(2, "0");
    return `${pad(Math.floor(minutes / 60))}:${pad(minutes % 60)}`;
}

export function fromServer({day, start, end}) {
    return {day, start: toMinutes(start), end: toMinutes(end)};
}

export function toServer({day, start, end}) {
    return {day, start: toText(start), end: toText(end)};
}

/** Joins windows of a day that touch, so that one choice may cross from one to the next. */
export function join(windows) {
    const joined = [];
    for (const window of [...windows].sort((a, b) => a.start - b.start)) {
        const before = joined.find((other) => other.day === window.day
            && other.end >= window.start);
        if (before) {
            before.end = Math.max(before.end, window.end);
        } else {
            joined.push({...window});
        }
    }
    return joined;
}

/** The ends of a window and every :00 and :30 between them, when lessons start. */
function marks({start, end}) {
    const inside = [];
    for (let at = (Math.floor(start / HALF_HOUR) + 1) * HALF_HOUR; at < end; at += HALF_HOUR) {
        inside.push(at);
    }
    return [start, ...inside, end];
}

/** Whether a lesson fits from one time to another; lessons start only on :00 and :30. */
function fits(start, end, lesson) {
    return end - Math.ceil(start / HALF_HOUR) * HALF_HOUR >= lesson;
}

/** When a choice on this day may start, so that a lesson still fits after it. */
export function starts(offered, day, shortest) {
    return offered.filter((window) => window.day === day)
        .flatMap((window) => marks(window).filter((at) => fits(at, window.end, shortest)));
}

/** When a choice that starts at this time may end. */
export function ends(offered, day, start, shortest) {
    const around = offered.find((window) => window.day === day
        && window.start <= start && start < window.end);
    return around ? marks(around).filter((at) => fits(start, at, shortest)) : [];
}

export function overlaps(a, b) {
    return a.day === b.day && a.start < b.end && b.start < a.end;
}
