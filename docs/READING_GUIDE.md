# Πώς να διαβάσεις το project από το μηδέν

Οδηγός για να καταλάβεις το tutor-scheduler με τη σειρά που χτίστηκε: πρώτα τα δεδομένα, μετά τη μηχανή, στο τέλος το κουμπί που τα ενώνει. Σε κάθε σταθμό λέει **τι διαβάζεις**, **τι να προσέξεις** και **με τι ελέγχεις ότι το κατάλαβες**.

Ο κανόνας για όλο τον οδηγό: **διάβαζε κάθε κλάση μαζί με το test της.** Τα tests εδώ είναι γραμμένα «στο χαρτί». Το Javadoc κάθε test class δίνει ένα μικρό πρόβλημα, και κάθε test λέει τι πρέπει να βγει και γιατί. Λύσε το πρόβλημα πρώτα μόνος σου και μετά σύγκρινε με το test.

Όλα τα αρχεία Java είναι κάτω από `backend/src/main/java/gr/skam/tutor/` (παρακάτω απλώς `tutor/`), και τα tests στο αντίστοιχο `backend/src/test/java/...`.

---

## Σταθμός 0: η εικόνα από ψηλά (30')

1. `docs/project-brief.md`: τι πρόβλημα λύνουμε και για ποιον.
2. `CLAUDE.md`: το roadmap και οι **αποφάσεις** (Α έως Φ). Κάθε «περίεργη» επιλογή στον κώδικα έχει από πίσω μια απόφαση εκεί. Όταν απορείς «γιατί έτσι;», ψάξε πρώτα εκεί.
3. Τρέξε το project:
   ```
   cd backend
   mvn -B -ntp verify                                         # όλος ο έλεγχος ποιότητας, ~6 λεπτά
   mvn spring-boot:run -Dspring-boot.run.profiles=dev         # H2 στη μνήμη + δεδομένα δοκιμής
   ```
   Με το προφίλ `dev`, το `DevDataRunner` φορτώνει έναν καθηγητή με 8 μαθητές και **τυπώνει το πρόγραμμα στο log**. Αυτό είναι το πρώτο αποτέλεσμα που αξίζει να δεις.

### Τα στρώματα (layers)

```
  βάση (SQL, Flyway)          db/migration/V1..V11
        │
  entity + repository         tutor/entity, tutor/repository     (JPA)
        │
  service                     tutor/service                      (κανόνες, transactions)
        │      ▲
        │      │  ScheduleProblemLoader: η ΜΟΝΑΔΙΚΗ γέφυρα
        ▼      │
  engine                      tutor/engine                       (καθαρή Java, ΧΩΡΙΣ Spring)
        │
  dto                         tutor/dto                          (ό,τι θα δει το app)
```

Η πιο σημαντική ιδέα της αρχιτεκτονικής: η **μηχανή (`engine`) δεν ξέρει τίποτα** για Spring, βάση ή ονόματα μαθητών. Παίρνει ένα immutable `ScheduleProblem` και δίνει ένα `Schedule`. Έτσι τη δοκιμάζεις με απλά unit tests, χωρίς βάση, και μένει ντετερμινιστική.

---

## Σταθμός 1: τα δεδομένα (1–2 ώρες)

Ξεκίνα από το SQL, που το ξέρεις ήδη.

| Διάβασε | Τι να προσέξεις |
|---|---|
| `resources/db/migration/V1__schema.sql` | Οι πίνακες και οι **constraints** (`check`, `unique`, FK με `on delete cascade`). Πολλοί κανόνες ελέγχονται εδώ, όχι μόνο στη Java. |
| `V2` έως `V11` | Πώς μεγάλωσε το schema. Μια migration που έχει τρέξει **δεν αλλάζει ποτέ**· κάθε αλλαγή μπαίνει σε νέο αρχείο. |
| `tutor/entity/Teacher`, `Student`, `Enrollment`, `TimePreference`, `TeacherTimeWindow`, `TravelTime`, `Region` | Πώς οι πίνακες γίνονται κλάσεις. Δες τον `protected` κενό constructor (τον θέλει η JPA) και ότι δεν υπάρχουν public setters. |
| `entity/WeeklyInterval`, `OfferedHours` | «Ώρες που προσφέρονται» = ώρες εργασίας μείον δεσμευμένες ώρες. |
| `entity/Region`, `StudentContact` | GDPR στην πράξη: μόνο **περιοχή**, ποτέ διεύθυνση· ελάχιστα στοιχεία επικοινωνίας. |
| `tutor/repository/*` | Spring Data: τα ονόματα των μεθόδων γίνονται queries. |

**Tests:** `repository/SchemaConstraintsTest` (η βάση αρνείται λάθος δεδομένα), `entity/OfferedHoursTest`.

**Έλεγχος:** Γράψε στο χαρτί τι γίνεται στη βάση όταν διαγράφεται ένας μαθητής. Ποιοι πίνακες χάνουν γραμμές μέσω `cascade`; Μετά επιβεβαίωσέ το στο `V4__timetables.sql`.

---

## Σταθμός 2: τα services που γεμίζουν τα δεδομένα (1–2 ώρες)

Κάθε service είναι ένα **public interface** (π.χ. `StudentService`) με μια **package-private** υλοποίηση (`DefaultStudentService`). Ο controller του σταδίου 4/5 θα βλέπει μόνο το interface.

Σειρά: `TeacherService` → `WeekService` → `LessonSetupService` → `TravelService` → `StudentService` (με `StudentChecks`) → `ReadinessService`.

Τι να προσέξεις:
- **`Problems` και `InvalidScheduleDataException`:** μια φόρμα με 3 λάθη τα παίρνει **και τα 3** μαζί, ως κωδικούς (`ProblemCode`). Δεν σταματά στο πρώτο.
- **`Teachers`:** κάθε service φορτώνει τον καθηγητή με τον ίδιο τρόπο. Αυτό είναι DRY.
- **`ReadinessService`:** η αναφορά «είναι έτοιμα τα δεδομένα;» που θα δει ο καθηγητής πριν πατήσει το κουμπί.
- **`@Transactional`:** το Spring τυλίγει το bean σε proxy. Μια κλήση `this.method()` **παρακάμπτει** τη συναλλαγή (βλ. `docs/CODE_STYLE.md` §2).

**Tests:** `StudentServiceTest`, `ReadinessServiceTest`, `CommittedWritesTest`.

**Έλεγχος:** Γιατί τα tests `Committed*Test` τρέχουν με `Propagation.NOT_SUPPORTED`, δηλαδή έξω από τη συναλλαγή του test; Η απάντηση είναι στο Javadoc του `CommittedEngineInputTest`.

---

## Σταθμός 3: η μηχανή (το μεγάλο κομμάτι, 3–5 ώρες)

Διάβασέ τη από έξω προς τα μέσα: πρώτα **τι υπόσχεται**, μετά **πώς**.

### 3α. Η είσοδος και η έξοδος
| Κλάση | Τι είναι |
|---|---|
| `WeekWindow` | Μια μέρα + ώρα αρχής/τέλους. Εσωτερικά σε **slots των 15 λεπτών από τη Δευτέρα 00:00**, ώστε κάθε σύγκριση ωρών να είναι σύγκριση ακεραίων. |
| `Learner`, `Course`, `GroupChoice` | Ο μαθητής όπως τον βλέπει η μηχανή: χωρίς όνομα, μόνο ό,τι επηρεάζει το πρόγραμμα. |
| `TravelMatrix`, `RegionTrip`, `School` | Χρόνοι μετακίνησης· το φροντιστήριο ως στάση (απόφαση Λ). |
| `ScheduleProblem`, `Adjustments` | Όλη η είσοδος, immutable. Ο constructor ελέγχει τα δεδομένα («fail loudly»). |
| `Schedule`, `PlacedLesson`, `Seat`, `UnplacedLesson`, `Score` | Η έξοδος: μαθήματα, όσα δεν χώρεσαν, και το κόστος ανά βαρύτητα. |
| **`Scheduler`** | **Το συμβόλαιο.** Διάβασέ το προσεκτικά: λέει τι εγγυάται η μηχανή, όχι πώς. |

### 3β. Πώς βρίσκεται η λύση
1. **`LessonOptions`, `ModelSize`:** πόσο μεγάλο θα βγει το μοντέλο, **πριν** φτιαχτεί. Πάνω από το όριο τα μαθήματα ξεκινούν (σχεδόν) μόνο στις :00, και αν ούτε έτσι χωρά, `TooManyOptionsException`. Test: `LessonOptionsTest`.
2. **`CandidateGenerator`:** φτιάχνει **όλα** τα πιθανά μαθήματα (`Candidate`: αντικείμενο, ώρα, μέγεθος ομάδας, σπίτι σε περιοχή). Ο solver απλώς **διαλέγει** ανάμεσά τους.
3. **`TimetableModel`:** οι μεταβλητές CP-SAT (`happens` ανά μάθημα, `seat` ανά μαθητή σε κάθε μάθημα) και οι **σκληροί κανόνες**: όχι επικαλύψεις, ένα μάθημα του αντικειμένου τη μέρα, `ALONE` = πάντα μόνος, οικοδεσπότης από την περιοχή.
4. **`TravelRoutes`:** η διαδρομή κάθε μέρας με `AddCircuit` (TSP μέσα στο ίδιο μοντέλο, απόφαση Ζ). Ένα arc υπάρχει μόνο όπου χωρά η διαδρομή (κανόνας Κ).
5. **`TimetableCosts`:** οι **4 βαρύτητες** ως γραμμικές εκφράσεις: τοποθέτηση, μόνος/ομάδα, προτίμηση (×3 η Γ΄ Λυκείου), μετακίνηση.
6. **`CpSatScheduler`:** κύρια μέθοδος η `solve`. Ελαχιστοποιεί **μία βαρύτητα τη φορά**, και μετά «καρφώνει» το αποτέλεσμα (`addLessOrEqual`) πριν περάσει στην επόμενη. Έτσι η σειρά είναι αυστηρή (απόφαση Β): η μετακίνηση δεν χαλάει ποτέ προτίμηση. Δες και γιατί το όριο είναι σε *deterministic time* (απόφαση Θ).
7. **`SimpleTimetable`:** μόνο αν ο solver δεν βρει **τίποτα**: ένα απλό πρόγραμμα χωρίς solver, για να ξεκινήσει από εκεί. Test: `SimpleTimetableTest`.
8. **`TimetableReader`:** μετατρέπει την απάντηση του solver σε `Schedule`.

**Tests:** `CandidateGeneratorTest`, `TimetableRulesTest`, `CpSatSchedulerTest`, `TravelRoutesTest`. Το `WeekOfFortyStudents` είναι το «ρεαλιστικό» φορτίο των 40 μαθητών.

### 3γ. Εναλλακτικές (στάδιο 3β)
`DifferentLessons` (πόσο διαφέρει μια εναλλακτική), `NoFewerLessons` (ποτέ λιγότερα μαθήματα από το καλύτερο), `EarlierTimetableHint` (ξεκινά από τη λύση που υπάρχει ήδη). Test: `AlternativeTest`.

### 3δ. Ο βοηθός (στάδιο 3γ)
`LockedLessons`, `SameLesson`, `LessonLock`, `LockConflict` (κλείδωμα· όσα δεν κρατούν μπαίνουν στην άκρη, το νεότερο κερδίζει) και `ForbiddenTime`, `ForbiddenTimes` (απαγόρευση). Tests: `LockedLessonTest`, `ForbiddenTimeTest`.

Η βασική ιδέα: τα κλειδώματα **ελέγχονται πριν ξεκινήσει ο solver**, ώστε ο solver να μη βρεθεί ποτέ σε αδύνατο μοντέλο. Μια απαγόρευση **μόνο κλείνει θέσεις**, και αφού το «να μείνει ένα μάθημα εκτός» επιτρέπεται πάντα, δεν μπορεί να κάνει το μοντέλο αδύνατο.

### 3ε. Ακυρώσεις (στάδιο 3δ)
Δεύτερη, μικρότερη μηχανή: δεν φτιάχνει πρόγραμμα, **αναδιατάσσει μία εβδομάδα** του ενεργού.

| Κλάση | Τι είναι |
|---|---|
| **`Rearranger`** | **Το συμβόλαιο:** τι μπορεί να μετακινηθεί, πού, και με ποια σειρά βαρυτήτων. Ξεκίνα από εδώ. |
| `WeekChange`, `Cancellation`, `WeekMoment` | Η είσοδος: το ενεργό πρόγραμμα, τα ακυρωμένα μαθήματα (με ή χωρίς αναπλήρωση) και το «τώρα». |
| `MakeupHours` | Οι ώρες αναπλήρωσης, του καθηγητή και κάθε μαθητή. Υπάρχουν μόνο στο `WeekChange`, ποτέ στο `ScheduleProblem`: έτσι το κανονικό πρόγραμμα δεν μπορεί να τις χρησιμοποιήσει. |
| `WeekTimes` | Σε ποιες άλλες ώρες μπορεί να πάει κάθε μάθημα. Απλή Java, πριν από τον solver, όπως ο `CandidateGenerator`. |
| `WeekModel`, `WeekCosts`, `CpSatRearranger` | Το μοντέλο και οι βαρύτητες, μία τη φορά: αναπλήρωση, χαμένος χρόνος, μαθητές που αλλάζουν ώρα, μετακίνηση. |
| `Rearrangement`, `LessonMove`, `WeekScore` | Η έξοδος: ποιος αλλάζει και πότε. |

Test: `RearrangementTest`.

**Έλεγχος:**
- Πάρε το πρόβλημα στο Javadoc του `LockedLessonTest` (3 μαθητές, 3 επιλογές) και βγάλε με το χέρι το `Score` του πρώτου test.
- Στο `CpSatScheduler.solve`: γιατί ένα `INFEASIBLE` στη 2η βαρύτητα σημαίνει bug, ενώ στην 1η όχι πάντα;

---

## Σταθμός 4: το κουμπί «Φτιάξε πρόγραμμα» (1–2 ώρες)

Ακολούθησε μία κλήση από την αρχή ως το τέλος:

```
ScheduleService.generate(teacherId)                 DefaultScheduleService
  ├─ ScheduleInputReader.read      σύντομη read-only συναλλαγή (REPEATABLE_READ)
  │     └─ ScheduleProblemLoader   entities → ScheduleProblem   (η γέφυρα)
  ├─ Scheduler.schedule + alternative   ΕΚΤΟΣ συναλλαγής (δεκάδες δευτερόλεπτα)
  └─ TimetableDrafts.replaceDrafts      σύντομη συναλλαγή: κλείδωμα γραμμής teacher,
        ├─ SavedSchedules               Schedule → entities
        └─ SavedTimetableReader         πίσω σε dto.Timetable, με τα σημερινά ονόματα
```

Τι να προσέξεις:
- **Γιατί το `DefaultScheduleService` ΔΕΝ είναι `@Transactional`:** μια συναλλαγή γύρω από τον solver θα κρατούσε μια σύνδεση της βάσης για όσο τρέχει ο solver (Javadoc της κλάσης).
- **`TimetableDrafts.lock`:** το διπλό πάτημα του κουμπιού και το `activate` εκτελούνται το ένα μετά το άλλο, γιατί κλειδώνουν τη γραμμή `teacher`.
- **Drafts και ενεργό πρόγραμμα:** κάθε build αντικαθιστά τα drafts, ποτέ το ενεργό (`TimetableService.activate`, πίνακας `active_timetable` με composite FK).
- **«Κι άλλη»:** `ScheduleService.another`, `alternative_of` (V6), `TimetablesChangedException` (απόφαση Σ).

**Tests:** `ScheduleServiceTest`, `CommittedScheduleTest`, `CommittedDraftsTest`, `CommittedAlternativesTest`, `TimetableServiceTest`.

**Έλεγχος:** Τι γίνεται αν ο καθηγητής διαγράψει μαθητή **όσο τρέχει ο solver**; Βρες την απάντηση στο Javadoc του `replaceDrafts`.

---

## Σταθμός 5: μετά το κουμπί, βοηθός και ακυρώσεις (1–2 ώρες)

### 5α. Ο βοηθός
`AssistantService` (κλείδωμα, απαγόρευση και η αναίρεσή τους), `AdjustmentsLoader` (από τη βάση στη μηχανή), `SetAsideLocks` (τα κλειδώματα που δεν κράτησαν, με ονόματα), `StudentErasure` (η διαγραφή μαθητή σβήνει ολόκληρα τα κλειδώματά του). Test: `CommittedAssistantTest`.

Πρόσεξε το `adjustments_version` (V7): κάθε αλλαγή το αυξάνει, και έτσι το «κι άλλη» καταλαβαίνει ότι το build είναι παλιό.

### 5β. Οι ακυρώσεις
Ακολούθησε πάλι μία κλήση από την αρχή ως το τέλος:

```
RearrangementService.rearrange(teacherId, input)    DefaultRearrangementService
  ├─ checkForm                     Δευτέρα; 1–2 ακυρώσεις; όχι δύο φορές το ίδιο μάθημα
  ├─ ActiveWeekReader.read         σύντομη read-only συναλλαγή: ενεργό πρόγραμμα + σημερινά δεδομένα
  │                                μόνο των μαθητών του (και οι ώρες αναπλήρωσης: MakeupHoursLoader)
  ├─ cancellations                 id → μάθημα· ό,τι έχει ξεκινήσει απορρίπτεται (ALREADY_BEGUN)
  ├─ Rearranger.rearrange          ΕΚΤΟΣ συναλλαγής (κάτω από 1 δευτερόλεπτο στους 40 μαθητές)
  └─ RearrangedWeeks.of            ids και ονόματα πίσω → dto.RearrangedWeek
```

Τι να προσέξεις:
- **Είναι πρόταση:** δεν αποθηκεύεται τίποτα, και το ενεργό πρόγραμμα μένει όπως ήταν. Η αποθήκευση έρχεται στο βήμα δ3.
- **Το «τώρα» διαβάζεται μία φορά,** από το injected `Clock`. Αν το διάβαζαν χωριστά ο έλεγχος και η μηχανή, ένα μάθημα θα μπορούσε να «ξεκινήσει» ανάμεσα στις δύο αναγνώσεις.
- **`RearrangedWeeks.Place`:** η μηχανή δεν ξέρει ids μαθημάτων. Τα ξαναβρίσκουμε από το ζευγάρι «σπίτι + ώρα», που είναι μοναδικό.

### Η επιβεβαίωση (δ3)

```
RearrangementService.confirm(teacherId, input, seen)
  ├─ ίδια βήματα με το rearrange   ξαναβγαίνει η πρόταση, με τα σημερινά δεδομένα
  ├─ σύγκριση με το seen           διαφορετική; WeekChangedException, δεν αποθηκεύεται τίποτα
  └─ WeekChangeStore.replace       σύντομη συναλλαγή: κλείδωμα γραμμής teacher, ξαναδιάβασμα,
                                   αποθήκευση μόνο των διαφορών (week_lesson_change)
```

- **`WeekLessonsReader`:** ενεργό πρόγραμμα + διαφορές = η εβδομάδα όπως είναι τώρα. Από εδώ ξεκινά και μια δεύτερη ακύρωση.
- **`WeekChangeStore`:** γιατί ξαναδιαβάζει την εβδομάδα **μετά** το κλείδωμα; Επειδή ο solver τρέχει εκτός συναλλαγής, και στο μεταξύ μπορεί να έχει αποθηκεύσει ένα δεύτερο πάτημα.
- **`TeachingWeekService`:** προβολή μιας εβδομάδας και αναίρεση.

**Tests:** `CommittedRearrangementTest`, `CancellationChecksTest`, `RearrangedWeeksTest`, `CommittedWeekChangesTest`, `CommittedWeekChangeStoreTest`, `WeekUndoTest`.

**Έλεγχος:** Ένα μάθημα παίρνει την ώρα ενός ακυρωμένου **στο ίδιο σπίτι**. Ποιο id πρέπει να έχει, και ποια γραμμή του `RearrangedWeeks` το εξασφαλίζει; Η απάντηση είναι στο `RearrangedWeeksTest`.

---

### 5γ. Το login (στάδιο 4α)
1. `config/SecurityConfig`: ποιος καλεί τι. Ό,τι δεν ανοίγει εδώ είναι κλειστό.
2. `config/BearerTokenFilter`: από το token στον καθηγητή, πριν από κάθε controller. Το `teacherId` έρχεται μόνο από εδώ.
3. `web/LoginController` → `DefaultLoginService` → `LoginCodes`: ο κωδικός ανήκει στο αίτημα (`requestId`), όχι στο email, ώστε ένας ξένος να μην αγγίζει τον κωδικό του καθηγητή. Η προσπάθεια μετριέται και γίνεται commit, **μετά** συγκρίνεται ο κωδικός (αργό BCrypt, χωρίς ανοιχτή συναλλαγή), και μια δεύτερη μικρή συναλλαγή τον σβήνει.
4. `LoginCodeMailer`: το email φεύγει μόνο μετά το commit και σε άλλο thread.
5. Τρέξε το `LoginApiTest`, ειδικά το `aCodeSentByFourDevicesAtOnceOpensOneSession`.

### 5δ. Το API του καθηγητή και τα σφάλματα (στάδιο 4β)
1. `web/SetupController`, `SubjectController`, `StudentController`: μόνο HTTP. Οι έλεγχοι μένουν στα services.
2. `web/ApiErrors`: κάθε exception γίνεται απάντηση με `code`. Τρέχει αφού τελειώσει η συναλλαγή.
3. `web/ConstraintConflict`: τι σημαίνει όταν αρνείται η ίδια η βάση.
4. `service/Teachers.lock`: γιατί το ζητούν και η εγγραφή μαθητή και η διαγραφή αντικειμένου.
5. Tests: `TeacherApiTest`, ειδικά το `anotherTeachersIdsDoNotExist` και όσα χρησιμοποιούν το `AtOnce`.

### 5ε. Η φόρμα του μαθητή (στάδιο 4γ)
1. `V11__student_form.sql`: γιατί το link του καθηγητή αποθηκεύεται αυτούσιο και το προσωπικό μόνο ως hash.
2. `web/StudentFormController` → `service/DefaultStudentFormService`: φόρμα, υποβολή, αλλαγή απάντησης.
3. `service/OpenForms.lockForAnswer`: γιατί το link ελέγχεται δύο φορές, πριν και μετά το κλείδωμα.
4. `Student.startOver` και το `flush` στο `StudentRegistration.change`: το Hibernate γράφει πρώτα τα INSERT και μετά τα DELETE.
5. `answers_version` (V11, `BuildStamps`): πώς ξέρει ο καθηγητής ότι μια απάντηση άλλαξε μετά το πρόγραμμα, χωρίς σύγκριση ωρών.
6. `config/RequestLimits`, `RequestCounter`: όρια ανά διεύθυνση, πριν από κάθε άλλη δουλειά.
7. Η σελίδα, `resources/static/student-form/`: `hours.js` (ώρες, σκέτη λογική), `texts.js` (κείμενα), `form.js` (ξεκίνα από το `open()` στο τέλος, μετά `send()`).
8. Tests: `StudentPagesTest`, `FormApiTest`, `AnswerAfterTimetableTest`, `ChangeWhileSolvingTest`, `RequestLimitsApiTest`.
9. **Από το στάδιο 6:** `PersonalLinkMail` και `PersonalLink` (το link φτάνει με email και το κουμπί επιβεβαιώνει τη διεύθυνση), `Outbox` και `OutboxSender` (πώς φεύγουν τα emails). Tests: `EmailConfirmationApiTest`, `CommittedOutboxTest`.
10. **Οι ώρες με email (στάδιο 6γ):** `DefaultHoursNewsService` → `HoursNewsReader` (ποιος δεν ξέρει την ώρα του) → `HoursMail` (το κείμενο, και τι ειπώθηκε). Το `WeeklyHours.summary()` είναι αυτό που συγκρίνεται. Test: `HoursNewsApiTest`.
11. **Οι αλλαγές μιας εβδομάδας με email (στάδιο 6δ):** `DefaultWeekNewsService` → `WeekNewsReader` → `WeekMail`, όπως στο 10, με το `StudentWeek.summary()` να συγκρίνεται. `EmailTopic`: ποιο νεότερο email αντικαθιστά ποιο παλιότερο. `EmailCleanup`: τι σβήνεται μετά από 30 μέρες. Tests: `WeekNewsApiTest`, `CommittedEmailCleanupTest`.
12. **Τα όρια στα emails:** `EmailLimits` (ποιος δικαιούται άλλο ένα σήμερα), με το `PeriodCounts` να μετρά και αρνείται και το `DailySlots` να αναβάλλει για την πρώτη μέρα με χώρο. Σκέψου γιατί όποιος έχει ήδη link δεν πρέπει να περιμένει (`mayWait`). `EmailLimitsTest`: διάβασέ το πρώτο, λέει κάθε όριο με ένα παράδειγμα.
13. **Όταν κάποιος γεμίζει τη φόρμα με ψεύτικους:** `AnswerLimit` (40 απαντήσεις την ώρα ανά link). Σκέψου γιατί μετρά και η απάντηση με γνωστό email. `StudentErasure.eraseAll`: μία συναλλαγή, άρα όλοι ή κανένας, και πρώτα τα κλειδώματα. Στην εφαρμογή, `DeleteStudentsScreen`. Tests: `FormBusyApiTest`, `StudentDeletionsApiTest`.

## Σταθμός 6: έλεγχος ποιότητας και CI (30')

- `backend/pom.xml`: τι τρέχει στο `mvn verify` (Checkstyle, PMD, CPD, SpotBugs, JaCoCo 60%).
- `backend/config/*`: οι κανόνες. Κάθε `[CI]` στο `docs/CODE_STYLE.md` αντιστοιχεί σε κανόνα εδώ.
- `.github/workflows/ci.yml`: τα ίδια σε κάθε push, και επιπλέον job με πραγματική PostgreSQL.

---

## Πώς να «σκαλίσεις» με ασφάλεια

1. **Ένα test μόνο**, χωρίς τα εργαλεία ποιότητας (δευτερόλεπτα αντί για λεπτά):
   ```
   mvn -B -ntp test -Dtest=LockedLessonTest -Dcheckstyle.skip -Dpmd.skip -Dcpd.skip -Dspotbugs.skip -Djacoco.skip
   ```
2. **Χάλασε κάτι επίτηδες και δες ποιο test πέφτει.** Π.χ. στο `ForbiddenTime.forbids` κάνε τη σύγκριση `startSlot == time.startSlot()` αντί για επικάλυψη: πέφτει το `aLessonDoesNotComeBackHalfAnHourLater`. Αν δεν πέσει κανένα test, βρήκες κενό στα tests.
3. **Άλλαξε μια βαρύτητα** (π.χ. τον πολλαπλασιαστή της Γ΄ Λυκείου στο `TimetableCosts`) και δες ποια tests αλλάζουν αποτέλεσμα.
4. Στο τέλος, `git restore .` για να γυρίσεις στην καθαρή κατάσταση.

---

## Μικρό λεξικό

| Όρος | Σημασία στο project |
|---|---|
| slot | 15 λεπτά· ο χρόνος μετριέται σε slots από τη Δευτέρα 00:00 |
| candidate | ένα μάθημα που *θα μπορούσε* να γίνει· ο solver διαλέγει ανάμεσά τους |
| seat | η θέση ενός μαθητή σε ένα μάθημα (μεταβλητή 0/1) |
| host | ο μαθητής στο σπίτι του οποίου γίνεται το μάθημα |
| βαρύτητα / weight | ένα από τα 4 κόστη, που ελαχιστοποιούνται με αυστηρή σειρά |
| build | ένα πάτημα του κουμπιού: το καλύτερο πρόγραμμα + οι εναλλακτικές του |
| draft / active | προσωρινό πρόγραμμα / αυτό που ισχύει για τη χρονιά |
| adjustments | κλειδώματα και απαγορεύσεις του καθηγητή |
| make-up / spare hours | αναπλήρωση ακυρωμένου μαθήματος / οι ώρες που κρατά ο καθηγητής μόνο γι' αυτήν |
| unplaced | «δεν χώρεσαν»: μαθήματα που ζητήθηκαν και δεν μπήκαν |
