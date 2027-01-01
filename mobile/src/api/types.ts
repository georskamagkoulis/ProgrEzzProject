// The shapes the server sends and accepts, as in the backend's DTOs.

/** The codes of the server's ErrorCode. */
export type ErrorCode =
    | "BAD_REQUEST"
    | "INVALID_DATA"
    | "NOT_FOUND"
    | "SUBJECT_IN_USE"
    | "REGION_IN_USE"
    | "CHANGED_MEANWHILE"
    | "FORM_FULL"
    | "NOT_READY"
    | "NEEDS_REBUILD"
    | "NO_WEEK_FOUND"
    | "TOO_MANY_REQUESTS"
    | "TOO_LARGE"
    | "SERVER_ERROR";

/** One problem with a field, such as {@code preferences[2].end}, by a ProblemCode. */
export interface DataProblem {
    field: string;
    code: string;
}

/** The body of every refusal, except 401 and 403, which have none. */
export interface ErrorBody {
    status?: number;
    code?: ErrorCode;
    problems?: DataProblem[];
    /** With SUBJECT_IN_USE, how many take the subject; with REGION_IN_USE, who lives there. */
    students?: number | string[];
    /** With REGION_IN_USE: what else needs the region. */
    school?: boolean;
    timetable?: boolean;
    openForm?: boolean;
}

/** The secret of this request for a code: the code works only together with it. */
export interface LoginCodeAnswer {
    requestId: string;
}

export interface LoginAnswer {
    token: string;
}

export interface TeacherProfile {
    displayName: string;
    email: string;
}

export type Day =
    | "MONDAY" | "TUESDAY" | "WEDNESDAY" | "THURSDAY" | "FRIDAY" | "SATURDAY" | "SUNDAY";

/** A weekly window; times are "HH:mm" when sent, and come back as "HH:mm:ss". */
export interface Window {
    day: Day;
    start: string;
    end: string;
}

export interface Week {
    work: Window[];
    blocked: Window[];
    makeup: Window[];
    schoolRegionId: number | null;
}

export interface Durations {
    durations: { groupSize: number; minutes: number }[];
}

export interface TravelTime {
    regionId: number;
    otherRegionId: number;
    minutes: number;
}

export interface TravelTimes {
    travelTimes: TravelTime[];
}

export interface Region {
    id: number;
    name: string;
}

/** One of the teacher's regions; added tells one they named themselves, which they can rename. */
export interface OwnRegion extends Region {
    added: boolean;
}

/** Lessons in a region only on some days, or not on some days. */
export type WishedDays = "ONLY_ON" | "NOT_ON";

export interface RegionWish {
    regionId: number;
    rule: WishedDays;
    /** One to six. */
    days: Day[];
}

/** At most so many lessons on a day; 0 for a day off. */
export interface DayWish {
    day: Day;
    atMost: number;
}

/** What the teacher would like of every timetable; read and sent as a whole. */
export interface Wishes {
    regions: RegionWish[];
    days: DayWish[];
}

export interface Subject {
    id: number;
    name: string;
}

export type Grade = "GYM_A" | "GYM_B" | "GYM_C" | "LYK_A" | "LYK_B" | "LYK_C";

export type GroupPreference = "EITHER" | "ALONE" | "GROUP";

export interface Enrollment {
    subjectId: number;
    lessonsPerWeek: number;
    groupPreference: GroupPreference;
}

/** A student's data, as the teacher reads and corrects it. */
export interface StudentInput {
    fullName: string;
    email: string;
    grade: Grade | null;
    regionId: number | null;
    enrollments: Enrollment[];
    /** In order of preference: the first is the best. */
    preferences: Window[];
    makeup: Window[];
}

export interface StudentSummary {
    id: number;
    fullName: string;
    grade: Grade;
    region: string;
    changedSinceTimetable: boolean;
    /** Until the student confirms it, nothing about their lessons is sent to their email. */
    emailConfirmed: boolean;
    /** A moment in UTC, such as "2026-12-25T10:05:00Z". */
    addedAt: string;
    /** Added by filling in the form, and not by the teacher. */
    fromForm: boolean;
    /** Has a lesson in the timetable in use. */
    inTimetable: boolean;
}

export interface PreferenceIssue {
    studentId: number;
    fullName: string;
    priority: number;
    window: Window;
    reason: string;
}

/** Two regions by name, in either direction. */
export interface RegionPair {
    region: string;
    otherRegion: string;
}

export interface Readiness {
    weekMissing: boolean;
    durationsMissing: boolean;
    schoolRegionMissing: boolean;
    /** The teacher has no region yet. */
    regionsMissing: boolean;
    preferences: PreferenceIssue[];
    missingTravelTimes: RegionPair[];
}

export interface FormLink {
    /** Null until the form is opened the first time. */
    token: string | null;
    open: boolean;
}

export interface CreatedId {
    id: number;
}

export interface AnswerLink {
    token: string;
}

// The timetable, as GET /api/timetables/build, /drafts and /active send it.

export interface TimetableSeat {
    studentId: number;
    fullName: string;
    /** 1 for the student's first choice; 0 for a time that was no preference. */
    preferenceRank: number;
}

export interface TimetableLesson {
    id: number;
    day: Day;
    /** "HH:mm:ss". */
    start: string;
    end: string;
    subject: string;
    /** The student at whose home the lesson is. */
    host: string;
    region: string;
    students: TimetableSeat[];
}

/** Lessons that did not fit. */
export interface TimetableGap {
    studentId: number;
    fullName: string;
    subject: string;
    missingLessons: number;
}

export type ChangeReason =
    | "STUDENTS_CHANGED"
    | "DURATION_CHANGED"
    | "OUTSIDE_WORK_HOURS"
    | "SCHOOL_OVER_LESSON"
    | "MAKEUP_HOURS_CHANGED"
    | "WISHES_CHANGED";

/** How today's data differs from the data the timetable was built with. */
export interface TimetableChange {
    reason: ChangeReason;
    lessonIds: number[];
    studentIds: number[];
}

/** The wishes a timetable does not keep, with the lessons each is about. */
export interface WishesNotKept {
    regions: { region: string; rule: WishedDays; days: Day[]; lessonIds: number[] }[];
    days: (DayWish & { lessonIds: number[] })[];
}

export interface Timetable {
    id: number;
    /** In week order. */
    lessons: TimetableLesson[];
    gaps: TimetableGap[];
    provenBest: boolean;
    needsRebuild: boolean;
    changes: TimetableChange[];
    /** Of the wishes as they are now; empty lists when it keeps them all. */
    wishesNotKept: WishesNotKept;
}

/** A student who does not know their weekly hours yet. */
export interface StudentToTell {
    id: number;
    fullName: string;
    /** False for one who was told hours before, and has no lesson any more. */
    hasLessons: boolean;
}

/** Who must be told their hours in the timetable in use, by name. */
export interface HoursNews {
    timetableId: number;
    needsRebuild: boolean;
    toEmail: StudentToTell[];
    /** They get no email until they confirm their address. */
    unconfirmed: StudentToTell[];
}

/** A student who does not know how one week is; without changes, it is as usual again. */
export interface StudentInWeek {
    id: number;
    fullName: string;
    hasChanges: boolean;
}

/** Who must be told of one week, as HoursNews for the hours of every week. */
export interface WeekNews {
    weekStart: string;
    toEmail: StudentInWeek[];
    unconfirmed: StudentInWeek[];
}

/** An email that did not leave at the first try; given up, it will not be tried again. */
export interface UnsentEmail {
    studentId: number;
    fullName: string;
    kind: "PERSONAL_LINK" | "WEEKLY_HOURS" | "WEEK_CHANGES";
    /** The Monday of the week it is about; null if it is not about one. */
    weekStart: string | null;
    givenUp: boolean;
}

// One week of the timetable in use, as GET /api/weeks/{monday} sends it.

/** When a lesson takes place in one week, by its id in the timetable. */
export interface LessonTime {
    lessonId: number;
    day: Day;
    start: string;
    end: string;
}

/** A lesson at another time for one week: the lesson at its earlier time, and the new one. */
export interface LessonChange {
    lesson: TimetableLesson;
    day: Day;
    start: string;
    end: string;
}

export interface TeachingWeek {
    /** The Monday, "yyyy-MM-dd". */
    weekStart: string;
    /** Those that take place, at their times this week. */
    lessons: TimetableLesson[];
    makeUps: LessonChange[];
    moves: LessonChange[];
    /** Cancelled and not made up, at their usual times. */
    notHeld: TimetableLesson[];
    cancellationsLeft: number;
    /** Too late to cancel, by the server's clock. */
    begunLessonIds: number[];
    /** There are changes, and it is not too late to take them all back. */
    canUndo: boolean;
}

/** A week as the server would arrange it after a cancellation. */
export interface RearrangedWeek {
    weekStart: string;
    /** Sent back as it is, to confirm. */
    before: LessonTime[];
    lessons: TimetableLesson[];
    makeUps: LessonChange[];
    moves: LessonChange[];
    /** To be made up, but no time was found. */
    noMakeUp: TimetableLesson[];
    provenBest: boolean;
}

/** What an alternative costs compared with the best. */
export interface Trade {
    lessonsAlone: number;
    /** How many more times it breaks a wish of the teacher. */
    brokenWishes: number;
    preferenceSteps: number;
    travelMinutes: number;
}

export interface Alternative {
    timetable: Timetable;
    pays: Trade;
}

/** A lesson the teacher keeps where it is, in every build. */
export interface LockedLesson {
    id: number;
    day: Day;
    /** "HH:mm:ss". */
    start: string;
    end: string;
    subject: string;
    host: string;
    region: string;
    /** Names, host included. */
    students: string[];
}

/** A time the teacher does not want for a student and subject, in any build. */
export interface ForbiddenTime {
    id: number;
    day: Day;
    start: string;
    end: string;
    student: string;
    subject: string;
}

/** All that the teacher asked of the next builds, each list in the order it was asked. */
export interface AdjustmentList {
    locks: LockedLesson[];
    forbidden: ForbiddenTime[];
}

export type SetAsideReason =
    | "NO_LONGER_FITS"
    | "FORBIDDEN"
    | "NO_TIME_TO_TRAVEL_TO_SCHOOL"
    | "OVERLAP"
    | "SAME_SUBJECT_SAME_DAY"
    | "MORE_THAN_LESSONS_PER_WEEK"
    | "NO_TIME_TO_TRAVEL";

/** A lock the build could not keep; it stays stored, and every build tries it again. */
export interface SetAsideLock {
    lock: LockedLesson;
    reason: SetAsideReason;
    /** The newer lock that won, if one alone did. */
    conflictsWithLockIds: number[];
}

export interface TimetableChoices {
    best: Timetable;
    /** Cheapest first. */
    alternatives: Alternative[];
    /** Not known any more after a restart of the server: empty then. */
    setAsideLocks: SetAsideLock[];
    /** Locked, forbidden or taken back since the build: it holds only in the next one. */
    adjustmentsChanged: boolean;
}

export type BuildState = "QUEUED" | "RUNNING" | "DONE" | "FAILED";

export type BuildFailure =
    | "NOT_READY"
    | "NOTHING_FOUND"
    | "TOO_MANY_OPTIONS"
    | "CHANGED_MEANWHILE"
    | "NO_BUILD"
    | "SERVER_ERROR";

/** How the latest "make timetable" or "one more" is going. */
export interface BuildStatus {
    kind: "BUILD" | "ANOTHER";
    state: BuildState;
    /** Null until the best timetable is saved. */
    choices: TimetableChoices | null;
    noMoreAlternatives: boolean;
    /** Null unless the state is FAILED. */
    failure: BuildFailure | null;
}
