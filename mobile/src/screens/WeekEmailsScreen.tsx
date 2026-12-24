import { useLoadOnFocus } from "../api/hooks";
import { StudentInWeek, WeekNews } from "../api/types";
import { useSendNews } from "../api/useSendNews";
import { weekDates } from "../texts";
import { Button, ErrorText, Loading, Paragraph, Screen } from "../ui/components";
import { Section } from "../ui/inputs";
import { OutcomeText, Unconfirmed, UnreadList } from "../ui/SendNews";

const PATH = "/api/emails/weeks";

function nameText({ fullName, hasChanges }: StudentInWeek): string {
    return hasChanges ? fullName : `${fullName}: οι αλλαγές δεν ισχύουν πια`;
}

/**
 * Emails the students the changes of single weeks, each week with a button of its own. A week
 * is here only while some student does not know it as it is.
 */
export default function WeekEmailsScreen() {
    const news = useLoadOnFocus<WeekNews[]>(PATH);
    const { send, sending, outcome, unread } = useSendNews(PATH, news);

    if (unread) {
        return <UnreadList outcome={outcome} error={news.error}
            onRetry={() => void news.reload()} />;
    }
    if (news.data === undefined) {
        return <Loading error={news.error} onRetry={() => void news.reload()} />;
    }
    return (
        <Screen>
            <OutcomeText outcome={outcome} />
            {news.error !== undefined && <ErrorText>{news.error}</ErrorText>}
            {news.data.length === 0 && (
                <Paragraph>
                    Δεν μένει αλλαγή εβδομάδας να στείλεις. Αν κάποιο email δεν μπορέσει να φύγει,
                    θα το δεις στην αρχική οθόνη.
                </Paragraph>
            )}
            {news.data.map(({ weekStart, toEmail, unconfirmed }) => (
                <Section key={weekStart} title={`Για την ${weekDates(weekStart)}`}>
                    {toEmail.length > 0 && (
                        <>
                            <Section title="Θα πάρουν email"
                                hint="Ο καθένας μόνο με τις δικές του αλλαγές.">
                                {toEmail.map((student) => (
                                    <Paragraph key={student.id}>{nameText(student)}</Paragraph>
                                ))}
                            </Section>
                            <Button title="Στείλε τις αλλαγές" busy={sending}
                                label={`Στείλε τις αλλαγές για την ${weekDates(weekStart)}`}
                                onPress={() => void send({
                                    weekStart, studentIds: toEmail.map(({ id }) => id),
                                })} />
                        </>
                    )}
                    <Unconfirmed what="την αλλαγή" students={unconfirmed.map((student) => (
                        { id: student.id, text: nameText(student) }))} />
                </Section>
            ))}
        </Screen>
    );
}
