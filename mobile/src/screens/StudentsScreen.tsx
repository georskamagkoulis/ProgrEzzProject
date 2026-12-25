import { router } from "expo-router";

import { useLoadOnFocus } from "../api/hooks";
import { StudentSummary } from "../api/types";
import { GRADE_NAMES } from "../texts";
import { Button, ErrorText, Loading, Paragraph, Screen } from "../ui/components";
import { ListRow } from "../ui/inputs";

/** Every student, by name; the list is read again on return from a student's screen. */
export default function StudentsScreen() {
    const students = useLoadOnFocus<StudentSummary[]>("/api/students");
    if (students.data === undefined) {
        return <Loading error={students.error} onRetry={() => void students.reload()} />;
    }
    return (
        <Screen>
            {/* A list read before stays on screen; say when it could not be read again. */}
            {students.error !== undefined && <ErrorText>{students.error}</ErrorText>}
            <Button title="Νέος μαθητής" onPress={() => router.push({
                pathname: "/students/[id]", params: { id: "new" },
            })} />
            {students.data.length > 1 && (
                <Button title="Σβήσε πολλούς" secondary
                    onPress={() => router.push("/students/delete")} />
            )}
            {students.data.length === 0 && (
                <Paragraph>
                    Δεν έχεις ακόμα μαθητές. Στείλε τους τη φόρμα, ή πρόσθεσέ τους εδώ.
                </Paragraph>
            )}
            {students.data.map((student) => (
                <ListRow key={student.id}
                    text={`${student.fullName}, ${GRADE_NAMES[student.grade]}, ${student.region}`
                        + (student.changedSinceTimetable ? ". Άλλαξε μετά το πρόγραμμα." : "")}
                    action="Άνοιξε" onAction={() => router.push({
                        pathname: "/students/[id]", params: { id: String(student.id) },
                    })}>
                    {!student.emailConfirmed && (
                        <Paragraph>Δεν έχει επιβεβαιώσει το email του.</Paragraph>
                    )}
                </ListRow>
            ))}
        </Screen>
    );
}
