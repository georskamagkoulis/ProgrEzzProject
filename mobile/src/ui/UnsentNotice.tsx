import { router } from "expo-router";

import { UnsentEmail } from "../api/types";
import { weekDates } from "../texts";
import { ListRow, Section } from "./inputs";

function subjectText({ kind, weekStart }: UnsentEmail): string {
    switch (kind) {
        case "PERSONAL_LINK":
            return "το προσωπικό link";
        case "WEEKLY_HOURS":
            return "οι ώρες του προγράμματος";
        case "WEEK_CHANGES":
            return weekStart === null ? "οι αλλαγές μιας εβδομάδας"
                : `οι αλλαγές για την ${weekDates(weekStart)}`;
    }
}

/** Opens the screen that can send it again. */
function openSender({ kind, studentId }: UnsentEmail) {
    switch (kind) {
        case "PERSONAL_LINK":
            return router.push({
                pathname: "/students/[id]", params: { id: String(studentId) },
            });
        case "WEEKLY_HOURS":
            return router.push("/hours-emails");
        case "WEEK_CHANGES":
            return router.push("/week-emails");
    }
}

function UnsentList({ title, hint, emails }: {
    title: string;
    hint: string;
    emails: UnsentEmail[];
}) {
    if (emails.length === 0) {
        return null;
    }
    return (
        <Section title={title} hint={hint}>
            {emails.map((email) => (
                <ListRow key={`${email.studentId} ${email.kind} ${email.weekStart}`}
                    text={`${email.fullName}: ${subjectText(email)}`} action="Άνοιξε"
                    onAction={() => openSender(email)} />
            ))}
        </Section>
    );
}

/** The emails that have trouble leaving; nothing at all while there are none. */
export function UnsentNotice({ emails }: { emails: UnsentEmail[] }) {
    return (
        <>
            <UnsentList title="Emails που μάλλον δεν έφτασαν"
                hint={"Πες το εσύ στους μαθητές, και δες αν το email τους είναι σωστό. Με το "
                    + "«Άνοιξε» μπορείς να ξαναστείλεις."}
                emails={emails.filter((email) => email.givenUp)} />
            <UnsentList title="Emails που καθυστερούν"
                hint="Δεν έφυγαν ακόμα. Η εφαρμογή ξαναδοκιμάζει μόνη της."
                emails={emails.filter((email) => !email.givenUp)} />
        </>
    );
}
