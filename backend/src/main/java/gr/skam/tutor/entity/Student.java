package gr.skam.tutor.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/**
 * A student of one teacher, with the subjects they take and their ranked time preferences.
 *
 * <p>The student is the root of its enrollments and preferences: they are added only through
 * {@link #enrollIn} and {@link #prefer}, saved together with the student (cascade) and
 * deleted with it, including when removed from the lists (orphan removal).
 *
 * <p>Personal data is kept to the minimum the timetable and its email need: name, email,
 * grade and region. There is no address, on purpose (GDPR).
 */
@Entity
@Table(name = "student")
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Teacher teacher;

    @Embedded
    private StudentContact contact;

    @Enumerated(EnumType.STRING)
    @Column(name = "grade", nullable = false, length = 5)
    private Grade grade;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "region_id", nullable = false)
    private Region region;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    // Not final, against PMD's ImmutableField: the JPA specification forbids final persistent
    // fields, because Hibernate replaces these lists with its own lazy-loading collections
    // when it loads a student. Agreed with Skam (stage 1); applies to these two fields only.
    @SuppressWarnings("PMD.ImmutableField")
    @OneToMany(mappedBy = "student", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Enrollment> enrollments = new ArrayList<>();

    @SuppressWarnings("PMD.ImmutableField")
    @OneToMany(mappedBy = "student", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("priority")
    private List<TimePreference> preferences = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "student_makeup_window",
            joinColumns = @JoinColumn(name = "student_id"))
    @OrderBy("day, start")
    private List<WeeklyInterval> makeupWindows = new ArrayList<>();

    @Embedded
    private PersonalLink link = PersonalLink.NONE;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    // The teacher's answers version of the student's registration or last change.
    @Column(name = "answer_version", nullable = false)
    private int answerVersion;

    /** Required by JPA, which instantiates entities through reflection. */
    protected Student() {
    }

    /**
     * Creates a student that is not yet saved, with no subjects and no preferences.
     *
     * @param teacher the student's teacher
     * @param contact the student's name and email
     * @param grade the school grade
     * @param region where the student lives, as a region only
     * @param createdAt when the student was added, from the injected clock
     * @throws NullPointerException if any argument is {@code null}
     */
    public Student(Teacher teacher, StudentContact contact, Grade grade, Region region,
            Instant createdAt) {
        this.teacher = Objects.requireNonNull(teacher, "teacher");
        this.contact = Objects.requireNonNull(contact, "contact");
        this.grade = Objects.requireNonNull(grade, "grade");
        this.region = Objects.requireNonNull(region, "region");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    /**
     * Adds a subject the student takes. Saved when the student is saved.
     *
     * <p>Range and duplicate checks are done by the service and the database
     * (1-5 lessons a week, one enrollment per subject).
     *
     * @param subject one of this student's teacher's subjects
     * @param lessonsPerWeek how many lessons of this subject a week
     * @param groupPreference alone, in a group, or either
     * @throws NullPointerException if {@code subject} or {@code groupPreference} is
     *                              {@code null}
     * @throws IllegalArgumentException if another teacher teaches {@code subject}: a student
     *                                  can never be enrolled in someone else's subject
     */
    public void enrollIn(Subject subject, int lessonsPerWeek, GroupPreference groupPreference) {
        if (!subject.isTaughtBy(teacher)) {
            throw new IllegalArgumentException("Subject belongs to another teacher");
        }
        enrollments.add(new Enrollment(this, subject, lessonsPerWeek, groupPreference));
    }

    /**
     * Adds one ranked time preference. Saved when the student is saved.
     *
     * <p>Rank checks (1..N without gaps, at most 10, unique) are done by the service and the
     * database.
     *
     * @param priority the rank of this choice, 1 being the first
     * @param interval the weekly time window the student can attend
     * @throws NullPointerException if {@code interval} is {@code null}
     */
    public void prefer(int priority, WeeklyInterval interval) {
        preferences.add(new TimePreference(this, priority, interval));
    }

    /**
     * Replaces the times the student could come for a lesson made up after a cancellation.
     * Saved when the student is saved. Not ranked, and never used for the normal timetable.
     *
     * @param windows the windows, in any order; copied
     * @throws NullPointerException if {@code windows} or an element is {@code null}
     */
    public void canMakeUpAt(List<WeeklyInterval> windows) {
        makeupWindows = new ArrayList<>(List.copyOf(windows));
    }

    /**
     * Records that the student confirmed the use of their data.
     *
     * @param moment when they confirmed being 15 or older, or that a parent knows
     * @throws NullPointerException if {@code moment} is {@code null}
     */
    public void confirm(Instant moment) {
        this.confirmedAt = Objects.requireNonNull(moment, "moment");
    }

    /**
     * Tells whether the student was added by their own answer to the form, which cannot be sent
     * without confirming: they confirmed at the very moment they were added.
     *
     * @return {@code false} for a student the teacher added, also after they confirmed: that
     *         was later, when they first changed their answer
     */
    public boolean isFromForm() {
        return createdAt.equals(confirmedAt);
    }

    /**
     * Tells whether the student has confirmed being 15 or older, or that a parent knows.
     *
     * @return {@code false} for a student the teacher added who has not changed their answer
     */
    public boolean isConfirmed() {
        return confirmedAt != null;
    }

    /**
     * Gives the student a personal link; an earlier one stops working.
     *
     * @param tokenHash the hash of the link's secret part, never the part itself
     * @param mailed whether the link goes only to the student's email, and to nobody else
     * @throws NullPointerException if {@code tokenHash} is {@code null}
     */
    public void answerLink(String tokenHash, boolean mailed) {
        this.link = link.replacedBy(Objects.requireNonNull(tokenHash, "tokenHash"), mailed);
    }

    /**
     * Tells whether a personal link was made for the student and still opens. They may never have
     * received it: its email may be waiting, or have been given up.
     *
     * @return {@code false} if they never had one, or it stopped working with their old email
     */
    public boolean hasLink() {
        return link.tokenHash() != null;
    }

    /**
     * Records that whoever has the personal link confirmed the email. Does nothing if the link
     * was not emailed, as it then shows nothing about the email, or if it is confirmed already.
     *
     * @param moment when they did
     * @throws NullPointerException if {@code moment} is {@code null}
     */
    public void confirmEmail(Instant moment) {
        this.link = link.confirmedAt(Objects.requireNonNull(moment, "moment"));
    }

    /**
     * Tells whether the personal link would confirm the email.
     *
     * @return {@code true} if the link was emailed and the email is not confirmed yet
     */
    public boolean isEmailToConfirm() {
        return link.canConfirmEmail();
    }

    /**
     * Tells whether the email is known to be the student's.
     *
     * @return {@code false} until they confirm the address they have now
     */
    public boolean isEmailConfirmed() {
        return link.emailConfirmedAt() != null;
    }

    /**
     * Starts a change of the student's answer: sets the new details and removes every subject,
     * preference and make-up window. Flush before adding the new ones: Hibernate inserts before
     * it deletes, and the new rows would collide with the old.
     *
     * <p>A new email is not confirmed, and a link emailed to the old one stops working: the old
     * one may have been a stranger's.
     *
     * @param newContact the name and email from now on
     * @param newGrade the grade from now on
     * @param version the teacher's answers version of this change
     * @throws NullPointerException if {@code newContact} or {@code newGrade} is {@code null}
     */
    public void startOver(StudentContact newContact, Grade newGrade, int version) {
        Objects.requireNonNull(newContact, "newContact");
        if (!newContact.email().equals(getEmail())) {
            link = link.afterNewEmail();
        }
        this.contact = newContact;
        this.grade = Objects.requireNonNull(newGrade, "newGrade");
        this.answerVersion = version;
        enrollments.clear();
        preferences.clear();
        makeupWindows.clear();
    }

    /**
     * Moves the student to another region. Callers decide who may: the student's own answer
     * refuses a new region, the teacher's correction allows it. Saved lessons at the student's
     * home keep the old region, so a lock of one no longer fits and is set aside.
     *
     * @param newRegion the region from now on
     * @throws NullPointerException if {@code newRegion} is {@code null}
     */
    public void moveTo(Region newRegion) {
        this.region = Objects.requireNonNull(newRegion, "newRegion");
    }

    /**
     * Tells whether the student changed their answer after some data was read.
     *
     * @param answersVersion the teacher's answers version in that data
     * @return {@code true} if the data does not have the student's last change
     */
    public boolean changedAfter(int answersVersion) {
        return answerVersion > answersVersion;
    }

    public Long getId() {
        return id;
    }

    public StudentContact getContact() {
        return contact;
    }

    public Grade getGrade() {
        return grade;
    }

    public Region getRegion() {
        return region;
    }

    /**
     * Returns the id of the student's region.
     *
     * @return the region id; reading it does not load a lazy region
     */
    public Long getRegionId() {
        return region.getId();
    }

    /**
     * Returns the student's email, so callers need not reach into {@link StudentContact}.
     *
     * @return the email, normalized as {@link Emails#normalize} does; never {@code null}
     */
    public String getEmail() {
        return contact.email();
    }

    /**
     * Returns the student's name, so callers need not reach into {@link StudentContact}.
     *
     * @return the full name, never {@code null}
     */
    public String getFullName() {
        return contact.fullName();
    }

    /**
     * Returns the name of the student's teacher.
     *
     * @return the name as the teacher wrote it; reading it loads the teacher if it is lazy
     */
    public String getTeacherName() {
        return teacher.getDisplayName();
    }

    /**
     * Returns the name of the student's region.
     *
     * @return the region name, such as Γαλάτσι; reading it loads the region if it is lazy
     */
    public String getRegionName() {
        return region.getName();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Returns the subjects the student takes.
     *
     * @return an unmodifiable copy, in the order they were added
     */
    public List<Enrollment> getEnrollments() {
        return List.copyOf(enrollments);
    }

    /**
     * Returns the student's time preferences.
     *
     * @return an unmodifiable copy, first choice first when loaded from the database
     */
    public List<TimePreference> getPreferences() {
        return List.copyOf(preferences);
    }

    /**
     * Returns the times the student could come for a lesson made up after a cancellation.
     *
     * @return an unmodifiable copy, in week order when loaded from the database; empty if none
     */
    public List<WeeklyInterval> getMakeupWindows() {
        return List.copyOf(makeupWindows);
    }
}
