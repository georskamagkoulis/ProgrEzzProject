// The shapes the server sends and accepts, as in the backend's DTOs.

/** The codes of the server's ErrorCode. */
export type ErrorCode =
    | "BAD_REQUEST"
    | "INVALID_DATA"
    | "NOT_FOUND"
    | "SUBJECT_IN_USE"
    | "CHANGED_MEANWHILE"
    | "FORM_FULL"
    | "FORM_PAUSED"
    | "TOO_MANY_REQUESTS"
    | "TOO_LARGE"
    | "SERVER_ERROR";

/** One problem with a field, such as {@code students[2].email}. */
export interface DataProblem {
    field: string;
    code: string;
}

/** The body of every refusal, except 401 and 403, which have none. */
export interface ErrorBody {
    status?: number;
    code?: ErrorCode;
    problems?: DataProblem[];
}

export interface LoginAnswer {
    token: string;
}

export interface TeacherProfile {
    displayName: string;
    email: string;
}
