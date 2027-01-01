import { ReactNode } from "react";
import { ActivityIndicator, Pressable, StyleSheet, Text, View } from "react-native";

import { ErrorText } from "./components";
import { colors, sizes } from "./theme";

/**
 * A number changed with two big buttons, never typed: no keyboard, no wrong characters.
 * format() says it in words, such as "16:30" or "60 λεπτά".
 */
export function Stepper({ label, value, onChange, min, max, step = 1, format = String }: {
    label: string;
    value: number;
    onChange: (value: number) => void;
    min: number;
    max: number;
    step?: number;
    format?: (value: number) => string;
}) {
    return (
        <View style={styles.stepper} accessible accessibilityRole="adjustable"
            accessibilityLabel={label} accessibilityValue={{ text: format(value) }}
            accessibilityActions={[{ name: "increment" }, { name: "decrement" }]}
            onAccessibilityAction={(event) => onChange(event.nativeEvent.actionName === "increment"
                ? Math.min(max, value + step) : Math.max(min, value - step))}>
            <Text style={styles.label}>{label}</Text>
            <View style={styles.row}>
                <StepButton sign="−" onPress={() => onChange(Math.max(min, value - step))}
                    disabled={value <= min} />
                <Text style={styles.value}>{format(value)}</Text>
                <StepButton sign="+" onPress={() => onChange(Math.min(max, value + step))}
                    disabled={value >= max} />
            </View>
        </View>
    );
}

function StepButton({ sign, onPress, disabled }: {
    sign: string;
    onPress: () => void;
    disabled: boolean;
}) {
    return (
        <Pressable onPress={onPress} disabled={disabled} importantForAccessibility="no"
            accessibilityElementsHidden
            style={({ pressed }) => [styles.step, disabled && styles.off, pressed && styles.pressed]}>
            <Text style={styles.stepText}>{sign}</Text>
        </Pressable>
    );
}

/** One choice out of a few, all visible at once: no drop-down to open. */
export function Choices<T extends string | number>({ label, options, value, onChange, error }: {
    label: string;
    options: { value: T; text: string }[];
    value: T | null;
    onChange: (value: T) => void;
    error?: string;
}) {
    return (
        <View style={styles.choices} accessibilityRole="radiogroup" accessibilityLabel={label}>
            <Text style={styles.label}>{label}</Text>
            <View style={styles.wrap}>
                {options.map((option) => {
                    const chosen = option.value === value;
                    return (
                        <Pressable key={option.value} onPress={() => onChange(option.value)}
                            accessibilityRole="radio" accessibilityState={{ checked: chosen }}
                            accessibilityLabel={option.text}
                            style={[styles.chip, chosen && styles.chosen]}>
                            <Text style={[styles.chipText, chosen && styles.chosenText]}>
                                {option.text}
                            </Text>
                        </Pressable>
                    );
                })}
            </View>
            {error !== undefined && <ErrorText>{error}</ErrorText>}
        </View>
    );
}

/** Any of a few choices, all visible at once; the chosen come in the order of the options. */
export function ManyChoices<T extends string | number>({ label, options, values, onChange }: {
    label: string;
    options: { value: T; text: string }[];
    values: T[];
    onChange: (values: T[]) => void;
}) {
    return (
        <View style={styles.choices}>
            <Text style={styles.label}>{label}</Text>
            <View style={styles.wrap}>
                {options.map(({ value, text }) => {
                    const chosen = values.includes(value);
                    return (
                        <Pressable key={value} accessibilityRole="checkbox"
                            accessibilityState={{ checked: chosen }} accessibilityLabel={text}
                            onPress={() => onChange(options.map((option) => option.value)
                                .filter((it) => (it === value ? !chosen : values.includes(it))))}
                            style={[styles.chip, chosen && styles.chosen]}>
                            <Text style={[styles.chipText, chosen && styles.chosenText]}>
                                {text}
                            </Text>
                        </Pressable>
                    );
                })}
            </View>
        </View>
    );
}

/** A part of a long screen, with its heading. */
export function Section({ title, hint, children }: {
    title: string;
    hint?: string;
    children: ReactNode;
}) {
    return (
        <View style={styles.section}>
            <Text style={styles.sectionTitle} accessibilityRole="header">{title}</Text>
            {hint !== undefined && <Text style={styles.hint}>{hint}</Text>}
            {children}
        </View>
    );
}

/**
 * A line of a list with its own small button, such as "Βγάλε". busy shows that this line's
 * action is under way; disabled, that another one is.
 */
export function ListRow({ text, action, onAction, busy = false, disabled = false, error,
    children }: {
    text: string;
    action?: string;
    onAction?: () => void;
    busy?: boolean;
    disabled?: boolean;
    error?: string;
    children?: ReactNode;
}) {
    return (
        <View style={styles.listRow}>
            <View style={styles.row}>
                <Text style={styles.rowText}>{text}</Text>
                {action !== undefined && onAction !== undefined && (
                    <RowAction text={text} action={action} onAction={onAction} busy={busy}
                        disabled={disabled} />
                )}
            </View>
            {children}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
        </View>
    );
}

/** The small button of a line, or one more under it; text is the line it is about. */
export function RowAction({ text, action, onAction, busy = false, disabled = false }: {
    text: string;
    action: string;
    onAction: () => void;
    busy?: boolean;
    disabled?: boolean;
}) {
    return (
        <Pressable onPress={onAction} disabled={busy || disabled}
            accessibilityRole="button" accessibilityLabel={`${action}: ${text}`}
            accessibilityState={{ disabled: busy || disabled, busy }}
            style={({ pressed }) => [
                styles.rowAction, disabled && !busy && styles.off,
                pressed && styles.pressed,
            ]}>
            {busy ? <ActivityIndicator color={colors.primary} />
                : <Text style={styles.rowActionText}>{action}</Text>}
        </Pressable>
    );
}

/** A line of a list to tick, pressed anywhere: easier to hit than a small box. */
export function CheckRow({ title, details, checked, onToggle, disabled = false }: {
    title: string;
    details: string;
    checked: boolean;
    onToggle: () => void;
    disabled?: boolean;
}) {
    return (
        <Pressable onPress={onToggle} disabled={disabled} accessibilityRole="checkbox"
            accessibilityLabel={`${title}. ${details}`}
            accessibilityState={{ checked, disabled }}
            style={({ pressed }) => [styles.checkRow, pressed && styles.pressed]}>
            <View style={[styles.box, checked && styles.chosen]}>
                {checked && <Text style={styles.tick}>✓</Text>}
            </View>
            <View style={styles.checkText}>
                <Text style={styles.label}>{title}</Text>
                <Text style={styles.hint}>{details}</Text>
            </View>
        </Pressable>
    );
}

const styles = StyleSheet.create({
    checkRow: {
        flexDirection: "row", alignItems: "center", gap: 12, minHeight: sizes.touch,
        paddingVertical: 8, borderBottomWidth: 1, borderBottomColor: "#e4e1d6",
    },
    box: {
        width: 32, height: 32, borderRadius: 6, borderWidth: 2, borderColor: colors.border,
        alignItems: "center", justifyContent: "center", backgroundColor: "#ffffff",
    },
    tick: { fontSize: 20, fontWeight: "700", color: colors.onPrimary },
    checkText: { flex: 1, gap: 2 },
    stepper: { gap: 6 },
    label: { fontSize: sizes.text, fontWeight: "600", color: colors.text },
    row: { flexDirection: "row", alignItems: "center", gap: 12 },
    value: {
        fontSize: sizes.text + 4, fontWeight: "700", color: colors.text, minWidth: 110,
        textAlign: "center",
    },
    step: {
        width: sizes.touch, height: sizes.touch, borderRadius: sizes.radius, borderWidth: 2,
        borderColor: colors.primary, alignItems: "center", justifyContent: "center",
    },
    stepText: { fontSize: 28, fontWeight: "700", color: colors.primary },
    off: { opacity: 0.35 },
    pressed: { opacity: 0.7 },
    choices: { gap: 6 },
    wrap: { flexDirection: "row", flexWrap: "wrap", gap: 8 },
    chip: {
        minHeight: 48, paddingHorizontal: 14, borderRadius: sizes.radius, borderWidth: 2,
        borderColor: colors.border, justifyContent: "center", backgroundColor: "#ffffff",
    },
    chosen: { borderColor: colors.primary, backgroundColor: colors.primary },
    chipText: { fontSize: sizes.text, color: colors.text },
    chosenText: { color: colors.onPrimary, fontWeight: "700" },
    section: {
        gap: 12, paddingTop: sizes.gap, borderTopWidth: 1, borderTopColor: colors.border,
    },
    sectionTitle: { fontSize: sizes.text + 4, fontWeight: "700", color: colors.text },
    hint: { fontSize: sizes.text - 2, color: colors.muted, lineHeight: sizes.text * 1.3 },
    listRow: {
        gap: 6, paddingVertical: 8, borderBottomWidth: 1, borderBottomColor: "#e4e1d6",
    },
    rowText: { flex: 1, fontSize: sizes.text, color: colors.text },
    rowAction: {
        minHeight: 48, paddingHorizontal: 12, justifyContent: "center",
        borderRadius: sizes.radius,
    },
    rowActionText: {
        fontSize: sizes.text, color: colors.primary, fontWeight: "700",
        textDecorationLine: "underline",
    },
});
