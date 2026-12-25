import { ErrorBoundaryProps } from "expo-router";

import { failureText } from "../texts";
import { Button, ErrorText, Screen } from "../ui/components";

/**
 * What the teacher sees when a screen breaks because of a fault in the app: a plain sentence,
 * never the error itself. During development, Expo still shows the error over it.
 */
export function ErrorScreen({ error, retry }: ErrorBoundaryProps) {
    return (
        <Screen withoutHeader>
            <ErrorText>{failureText(error)}</ErrorText>
            <Button title="Δοκίμασε ξανά" onPress={() => void retry()} />
        </Screen>
    );
}
