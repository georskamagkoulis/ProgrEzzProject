import { useState } from "react";

import { startBuild, startFailureText } from "../api/build";
import { useBuildStatus } from "../api/useBuildStatus";
import { BuildStatus } from "../api/types";
import { useSession } from "../auth/session";
import { BUILD_FAILURES } from "../texts";
import { Button, ErrorText, Loading, Notice, Paragraph, Screen, Title } from "../ui/components";
import { TimetableView } from "../ui/TimetableView";

/** How the build goes, in the teacher's words; nothing once it failed. */
export function progressText(status: BuildStatus): string | undefined {
    if (status.state === "QUEUED") {
        return "Περιμένει τη σειρά του. Ξεκινά σε λίγο.";
    }
    if (status.state === "DONE") {
        return "Το πρόγραμμα είναι έτοιμο.";
    }
    if (status.state !== "RUNNING") {
        return undefined;
    }
    return status.choices === null
        ? "Φτιάχνεται το πρόγραμμα. Θέλει περίπου ένα λεπτό. Μπορείς να φύγεις από την οθόνη "
            + "και να γυρίσεις."
        : "Αυτό είναι το καλύτερο πρόγραμμα. Ψάχνονται ακόμα εναλλακτικές.";
}

/**
 * The timetable being made: how it is going, every few seconds, and the best timetable as
 * soon as it is saved, by day. If the build failed, why, with a button to make it again.
 */
export default function BuildScreen() {
    const { call } = useSession();
    const { status, error, none, askAgain } = useBuildStatus();
    // What was shown when the teacher pressed "make": the button stays busy until the server
    // tells something newer, so the old failure does not show again in between.
    const [pressedOn, setPressedOn] = useState<{ status?: BuildStatus; none: boolean }>();
    const [startError, setStartError] = useState<string>();
    const starting = pressedOn !== undefined && pressedOn.status === status
        && pressedOn.none === none;

    async function buildAgain() {
        setPressedOn({ status, none });
        setStartError(undefined);
        try {
            await startBuild(call);
            askAgain();
        } catch (failure) {
            setStartError(startFailureText(failure));
            setPressedOn(undefined);
        }
    }

    if (status === undefined && !none) {
        return <Loading error={error} onRetry={askAgain} />;
    }
    const progress = status === undefined ? undefined : progressText(status);
    const failed = status?.state === "FAILED" ? status.failure ?? "SERVER_ERROR" : undefined;
    const choices = none ? null : status?.choices ?? null;

    return (
        <Screen>
            {none && <Paragraph>Δεν φτιάχνεται πρόγραμμα αυτή τη στιγμή.</Paragraph>}
            {progress !== undefined && <Notice>{progress}</Notice>}
            {failed !== undefined && startError === undefined && (
                <ErrorText>{BUILD_FAILURES[failed]}</ErrorText>
            )}
            {(none || failed !== undefined) && (
                <Button title="Φτιάξε πρόγραμμα" busy={starting}
                    onPress={() => void buildAgain()} />
            )}
            {startError !== undefined && <ErrorText>{startError}</ErrorText>}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            {choices !== null && (
                <>
                    <Title>Το καλύτερο πρόγραμμα</Title>
                    <TimetableView timetable={choices.best} />
                </>
            )}
        </Screen>
    );
}
