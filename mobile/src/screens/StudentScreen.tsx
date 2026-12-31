import { router, useLocalSearchParams } from "expo-router";
import { useState } from "react";
import { Alert, Share } from "react-native";

import { ApiError } from "../api/client";
import { useLoad, useLoadOnFocus, useSave } from "../api/hooks";
import {
    AnswerLink, Enrollment, Grade, GroupPreference, Region, StudentInput, StudentSummary,
    Subject,
} from "../api/types";
import { useSession } from "../auth/session";
import { apiUrl } from "../config";
import { GRADE_NAMES, GROUP_NAMES, failureText, waitText } from "../texts";
import { shortWindow } from "../time";
import { Button, ErrorText, Field, Loading, Paragraph, Screen } from "../ui/components";
import { Choices, Section, Stepper } from "../ui/inputs";
import { RegionPicker } from "../ui/RegionPicker";
import { WindowList } from "../ui/WindowList";

const EMPTY: StudentInput = {
    fullName: "", email: "", grade: null, regionId: null, enrollments: [], preferences: [],
    makeup: [],
};

/** The route's id: "new" for a student the teacher adds, otherwise the student's id. */
export default function StudentScreen() {
    const { id } = useLocalSearchParams<{ id: string }>();
    const isNew = id === "new";
    const subjects = useLoad<Subject[]>("/api/subjects");
    const regions = useLoad<Region[]>("/api/regions");
    const student = useLoad<StudentInput>(isNew ? null : `/api/students/${id}`);
    // Only the list says whether the email is confirmed. The screen opens without waiting for it.
    const students = useLoadOnFocus<StudentSummary[]>(isNew ? null : "/api/students");
    const emailConfirmed = students.data?.find((it) => String(it.id) === id)?.emailConfirmed;
    const saved = isNew ? EMPTY : student.data;
    if (subjects.data === undefined || regions.data === undefined || saved === undefined) {
        return <Loading error={subjects.error ?? regions.error ?? student.error}
            onRetry={() => void Promise.all([subjects.reload(), regions.reload(),
                student.reload(), students.reload()])} />;
    }
    return <StudentEditor studentId={isNew ? undefined : id} subjects={subjects.data}
        regions={regions.data} saved={saved} emailConfirmed={emailConfirmed} />;
}

/** Why the link did not leave by email; the server allows only a few in a day. */
function notSentText(failure: unknown): string {
    if (failure instanceof ApiError && failure.status === 429) {
        return "Έφυγαν ήδη πολλά emails με link σήμερα. Αν του έχει σταλεί, πες στον μαθητή να "
            + "κοιτάξει και στα ανεπιθύμητα. Αλλιώς, δοκίμασε ξανά "
            + `${waitText(failure.retryAfter)}.`;
    }
    return failure instanceof ApiError ? failureText(failure)
        : "Δεν στάλθηκε. Πάτα ξανά «Στείλε link με email».";
}

/** emailConfirmed is of the address stored; undefined while it is not known. */
function StudentEditor({ studentId, subjects, regions, saved, emailConfirmed }: {
    studentId?: string;
    subjects: Subject[];
    regions: Region[];
    saved: StudentInput;
    emailConfirmed?: boolean;
}) {
    const { call } = useSession();
    const { saving, problems, error, save, forget } = useSave();
    const [student, setStudent] = useState<StudentInput>({
        ...saved,
        preferences: saved.preferences.map(shortWindow),
        makeup: saved.makeup.map(shortWindow),
    });
    const [linkError, setLinkError] = useState<string>();
    const [linkSent, setLinkSent] = useState(false);
    const [sendingLink, setSendingLink] = useState(false);

    /** Every edit makes the server's last problems out of date. */
    function change(part: Partial<StudentInput>) {
        forget();
        setStudent((current) => ({ ...current, ...part }));
    }

    function toggle(subject: Subject) {
        const taken = student.enrollments.some((it) => it.subjectId === subject.id);
        change({
            enrollments: taken
                ? student.enrollments.filter((it) => it.subjectId !== subject.id)
                : [...student.enrollments, {
                    subjectId: subject.id, lessonsPerWeek: 1, groupPreference: "EITHER",
                }],
        });
    }

    function changeEnrollment(subjectId: number, part: Partial<Enrollment>) {
        change({ enrollments: student.enrollments.map((it) => (it.subjectId === subjectId
            ? { ...it, ...part } : it)) });
    }

    async function store() {
        const done = await save(() => (studentId === undefined
            ? call("POST", "/api/students", student)
            : call("PUT", `/api/students/${studentId}`, student)));
        if (done) {
            router.back();
        }
    }

    async function remove() {
        if (studentId !== undefined
            && await save(() => call("DELETE", `/api/students/${studentId}`))) {
            router.back();
        }
    }

    function askToRemove() {
        Alert.alert(
            `Να σβηστεί ο μαθητής ${saved.fullName};`,
            "Σβήνονται όλα του τα στοιχεία, και δεν γυρίζουν πίσω. Αν είναι σε πρόγραμμα, το "
                + "πρόγραμμα θα θέλει ξαναφτιάξιμο.",
            [
                { text: "Όχι", style: "cancel" },
                { text: "Σβήσ' τον", style: "destructive", onPress: () => void remove() },
            ],
        );
    }

    /** To the address stored, not to one being typed above. */
    async function emailNewLink() {
        setLinkError(undefined);
        setLinkSent(false);
        setSendingLink(true);
        try {
            await call("POST", `/api/students/${studentId}/answer-link/email`);
            setLinkSent(true);
        } catch (failure) {
            setLinkError(notSentText(failure));
        } finally {
            setSendingLink(false);
        }
    }

    function askToEmailLink() {
        Alert.alert(`Να σταλεί link στο ${saved.email};`,
            "Με αυτό ο μαθητής επιβεβαιώνει το email του και αλλάζει τις ώρες του. Αν είχε άλλο "
                + "link, θα σταματήσει να δουλεύει.",
            [
                { text: "Όχι", style: "cancel" },
                { text: "Στείλ' το", onPress: () => void emailNewLink() },
            ]);
    }

    /** A new personal link replaces the old one, which stops working at once. */
    async function shareNewLink() {
        setLinkError(undefined);
        setLinkSent(false);
        try {
            const link = await call<AnswerLink>("POST", `/api/students/${studentId}/answer-link`);
            await Share.share({
                message: "Το προσωπικό σου link για να δεις ή να αλλάξεις τις ώρες σου: "
                    + `${apiUrl()}/answer#${link.token}`,
            });
        } catch (failure) {
            setLinkError(failure instanceof ApiError ? failureText(failure)
                : "Δεν άνοιξε η κοινοποίηση. Πάτα ξανά «Νέο προσωπικό link».");
        }
    }

    function askForNewLink() {
        Alert.alert("Νέο προσωπικό link;",
            "Το παλιό link του μαθητή θα σταματήσει να δουλεύει. Μετά διαλέγεις πώς θα του το "
                + "στείλεις. Αυτό το link δεν επιβεβαιώνει το email του.",
            [
                { text: "Όχι", style: "cancel" },
                { text: "Νέο link", onPress: () => void shareNewLink() },
            ]);
    }

    return (
        <Screen>
            <Field label="Ονοματεπώνυμο" value={student.fullName}
                onChangeText={(fullName) => change({ fullName })} error={problems.fullName} />
            <Field label="Email" value={student.email} onChangeText={(email) => change({ email })}
                autoCapitalize="none" autoCorrect={false} keyboardType="email-address"
                error={problems.email} />
            {studentId !== undefined && student.email !== saved.email && (
                <Paragraph>
                    Μετά την αποθήκευση, πάτα «Στείλε link με email» για να επιβεβαιώσει ο μαθητής
                    τη νέα διεύθυνση. Ό,τι link είχε πάει στην παλιά δεν θα ισχύει.
                </Paragraph>
            )}
            {emailConfirmed !== undefined && student.email === saved.email && (
                <Paragraph>
                    {emailConfirmed ? "Έχει επιβεβαιώσει το email του."
                        : "Δεν έχει επιβεβαιώσει το email του. Μέχρι τότε δεν του στέλνονται οι "
                            + "ώρες του. Αν δεν έχει link, πάτα «Στείλε link με email» πιο κάτω."}
                </Paragraph>
            )}
            <Choices<Grade> label="Τάξη" value={student.grade} error={problems.grade}
                onChange={(grade) => change({ grade })}
                options={(Object.keys(GRADE_NAMES) as Grade[])
                    .map((value) => ({ value, text: GRADE_NAMES[value] }))} />
            <RegionPicker label="Περιοχή" regions={regions} value={student.regionId}
                onChange={(regionId) => change({ regionId })} error={problems.regionId} />
            <Section title="Μαθήματα">
                {subjects.length === 0 && (
                    <Paragraph>
                        Βάλε πρώτα τα μαθήματά σου, από την αρχική, στο «Ώρες και μαθήματα».
                    </Paragraph>
                )}
                {subjects.map((subject) => {
                    const index = student.enrollments.findIndex((it) => it.subjectId === subject.id);
                    const enrollment = student.enrollments[index];
                    return (
                        <Section key={subject.id} title={subject.name}>
                            <Button title={enrollment === undefined ? "Το παίρνει" : "Δεν το παίρνει"}
                                secondary onPress={() => toggle(subject)} />
                            {enrollment !== undefined && <>
                                <Stepper label="Μαθήματα την εβδομάδα"
                                    value={enrollment.lessonsPerWeek} min={1} max={5}
                                    onChange={(lessonsPerWeek) =>
                                        changeEnrollment(subject.id, { lessonsPerWeek })} />
                                <Choices<GroupPreference> label="Ομάδα"
                                    value={enrollment.groupPreference}
                                    onChange={(groupPreference) =>
                                        changeEnrollment(subject.id, { groupPreference })}
                                    options={(Object.keys(GROUP_NAMES) as GroupPreference[])
                                        .map((value) => ({ value, text: GROUP_NAMES[value] }))} />
                                {problems[`enrollments[${index}].subjectId`] !== undefined && (
                                    <ErrorText>
                                        {problems[`enrollments[${index}].subjectId`] ?? ""}
                                    </ErrorText>
                                )}
                            </>}
                        </Section>
                    );
                })}
                {problems.enrollments !== undefined && <ErrorText>{problems.enrollments}</ErrorText>}
            </Section>
            <WindowList title="Ώρες που μπορεί" list="preferences" ranked
                windows={student.preferences} onChange={(preferences) => change({ preferences })}
                problems={problems} empty="Δεν έχει ακόμα ώρες."
                hint="Με σειρά προτίμησης: η πρώτη είναι αυτή που θέλει περισσότερο." />
            <WindowList title="Ώρες για αναπληρώσεις" list="makeup" windows={student.makeup}
                onChange={(makeup) => change({ makeup })} problems={problems}
                empty="Καμία. Δεν είναι υποχρεωτικές."
                hint="Μόνο μέσα στις δικές σου ώρες για αναπληρώσεις." />
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            <Button title="Αποθήκευση" onPress={() => void store()} busy={saving} />
            {studentId !== undefined && <>
                <Button title="Στείλε link με email" secondary onPress={askToEmailLink}
                    busy={sendingLink} />
                {linkSent && <Paragraph>Το email φεύγει σε λίγο για το {saved.email}.</Paragraph>}
                <Button title="Νέο προσωπικό link" secondary onPress={askForNewLink} />
                {linkError !== undefined && <ErrorText>{linkError}</ErrorText>}
                <Button title="Σβήσε τον μαθητή" secondary onPress={askToRemove}
                    disabled={saving} />
            </>}
        </Screen>
    );
}
