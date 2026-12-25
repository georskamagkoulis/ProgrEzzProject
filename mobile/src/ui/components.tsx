import { ReactNode, useEffect } from "react";
import {
    AccessibilityInfo, ActivityIndicator, KeyboardAvoidingView, Platform, Pressable, ScrollView, StyleSheet, Text,
    TextInput, TextInputProps, View,
} from "react-native";
import { SafeAreaView } from "react-native-safe-area-context";

import { colors, sizes } from "./theme";

/**
 * A whole screen: scrolls, and keeps the fields above the keyboard. The footer stays in view
 * below a long list, such as the button for what was chosen in it. The navigator's header keeps
 * the top clear of the clock and the camera; withoutHeader, the screen does.
 */
export function Screen({ children, footer, withoutHeader = false }: {
    children: ReactNode;
    footer?: ReactNode;
    withoutHeader?: boolean;
}) {
    return (
        <SafeAreaView style={styles.safe}
            edges={withoutHeader ? undefined : ["bottom", "left", "right"]}>
            <KeyboardAvoidingView style={styles.safe}
                behavior={Platform.OS === "ios" ? "padding" : undefined}>
                <ScrollView contentContainerStyle={styles.content}
                    keyboardShouldPersistTaps="handled">
                    {children}
                </ScrollView>
                {footer !== undefined && <View style={styles.footer}>{footer}</View>}
            </KeyboardAvoidingView>
        </SafeAreaView>
    );
}

export function Title({ children }: { children: ReactNode }) {
    return <Text style={styles.title} accessibilityRole="header">{children}</Text>;
}

export function Paragraph({ children }: { children: ReactNode }) {
    return <Text style={styles.text}>{children}</Text>;
}

/** A problem to show; read out by VoiceOver and TalkBack as soon as it appears. */
export function ErrorText({ children }: { children: string }) {
    useAnnouncement(children);
    return <Text style={styles.error} accessibilityRole="alert">{children}</Text>;
}

/** News that is not a problem, such as "we asked for a new code"; read out as it appears. */
export function Notice({ children }: { children: string }) {
    useAnnouncement(children);
    return <Text style={styles.text}>{children}</Text>;
}

// Android's live regions do nothing on iOS: announcing works on both.
function useAnnouncement(text: string) {
    useEffect(() => {
        AccessibilityInfo.announceForAccessibility(text);
    }, [text]);
}

/** label is what a screen reader says, when the title alone does not tell which one it is. */
export function Button({ title, label = title, onPress, busy = false, disabled = false,
    secondary = false }: {
    title: string;
    label?: string;
    onPress: () => void;
    busy?: boolean;
    disabled?: boolean;
    secondary?: boolean;
}) {
    const off = busy || disabled;
    return (
        <Pressable onPress={onPress} disabled={off} accessibilityRole="button"
            accessibilityLabel={label}
            accessibilityState={{ disabled: off, busy }}
            style={({ pressed }) => [
                styles.button, secondary && styles.secondary, off && styles.off,
                pressed && styles.pressed,
            ]}>
            {busy
                ? <ActivityIndicator color={secondary ? colors.primary : colors.onPrimary} />
                : <Text style={[styles.buttonText, secondary && styles.secondaryText]}>
                    {title}
                </Text>}
        </Pressable>
    );
}

/**
 * What a screen shows until its data arrives: a spinner, or what went wrong with a button to
 * try again.
 */
export function Loading({ error, onRetry }: { error?: string; onRetry: () => void }) {
    return (
        <Screen>
            {error === undefined
                ? <ActivityIndicator size="large" color={colors.primary}
                    accessibilityLabel="Φορτώνει" />
                : <>
                    <ErrorText>{error}</ErrorText>
                    <Button title="Δοκίμασε ξανά" onPress={onRetry} />
                </>}
        </Screen>
    );
}

/** A labelled field; the label stays visible while typing. */
export function Field({ label, error, ...input }: TextInputProps & {
    label: string;
    error?: string;
}) {
    return (
        <View style={styles.field}>
            {/* The field itself carries the label for screen readers: read once, not twice. */}
            <Text style={styles.label} accessible={false} importantForAccessibility="no"
                accessibilityElementsHidden>
                {label}
            </Text>
            <TextInput accessibilityLabel={label} placeholderTextColor={colors.muted}
                style={[styles.input, error !== undefined && styles.inputWithError]} {...input} />
            {error !== undefined && <ErrorText>{error}</ErrorText>}
        </View>
    );
}

const styles = StyleSheet.create({
    safe: { flex: 1, backgroundColor: colors.background },
    content: { padding: sizes.gap * 1.5, gap: sizes.gap },
    footer: {
        padding: sizes.gap, gap: sizes.gap / 2, borderTopWidth: 1, borderTopColor: colors.border,
    },
    title: { fontSize: sizes.title, fontWeight: "700", color: colors.text },
    text: { fontSize: sizes.text, lineHeight: sizes.text * 1.4, color: colors.text },
    error: { fontSize: sizes.text, color: colors.error },
    field: { gap: 6 },
    label: { fontSize: sizes.text, fontWeight: "600", color: colors.text },
    input: {
        minHeight: sizes.touch, borderWidth: 2, borderColor: colors.border,
        borderRadius: sizes.radius, paddingHorizontal: 14, fontSize: sizes.text + 2,
        color: colors.text, backgroundColor: "#ffffff",
    },
    inputWithError: { borderColor: colors.error },
    button: {
        minHeight: sizes.touch, borderRadius: sizes.radius, backgroundColor: colors.primary,
        alignItems: "center", justifyContent: "center", paddingHorizontal: 20,
    },
    secondary: { backgroundColor: "transparent", borderWidth: 2, borderColor: colors.primary },
    off: { opacity: 0.5 },
    pressed: { opacity: 0.8 },
    buttonText: { fontSize: sizes.text, fontWeight: "700", color: colors.onPrimary },
    secondaryText: { color: colors.primary },
});
