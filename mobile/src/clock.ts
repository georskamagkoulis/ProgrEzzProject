import { Day } from "./api/types";
import { DAYS } from "./time";

/**
 * The day it is on this phone; its own module, so that tests choose the day. Only for what to
 * show first: whether a lesson has begun is for the server to say.
 */
export function today(): Day {
    // getDay() counts from Sunday.
    return DAYS[(new Date().getDay() + 6) % 7]!;
}
