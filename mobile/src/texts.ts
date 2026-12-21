import { ApiError } from "./api/client";

/** How long to wait, in words, from seconds. */
export function waitText(seconds: number): string {
    if (seconds <= 60) {
        return "σε ένα λεπτό";
    }
    const minutes = Math.ceil(seconds / 60);
    if (minutes < 60) {
        return `σε ${minutes} λεπτά`;
    }
    const hours = Math.ceil(minutes / 60);
    return hours === 1 ? "σε μία ώρα" : `σε ${hours} ώρες`;
}

/** What to tell the teacher about a failed request, when no screen knows better. */
export function failureText(error: unknown): string {
    if (!(error instanceof ApiError)) {
        return "Κάτι πήγε στραβά στην εφαρμογή. Κλείσ' την και άνοιξέ την ξανά.";
    }
    if (error.status === 0) {
        return "Δεν υπάρχει σύνδεση με τον server. Έλεγξε το internet σου και δοκίμασε ξανά.";
    }
    if (error.status === 429) {
        return `Έγιναν πολλές προσπάθειες. Δοκίμασε ξανά ${waitText(error.retryAfter)}.`;
    }
    if (error.signedOut) {
        return "Η σύνδεσή σου έληξε. Συνδέσου ξανά.";
    }
    return "Κάτι πήγε στραβά από τη δική μας πλευρά. Δοκίμασε ξανά σε λίγο.";
}
