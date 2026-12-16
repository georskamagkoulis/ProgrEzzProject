# Οδηγός στυλ Java — tutor-scheduler

Βασισμένος στις σημειώσεις «Java Style» του μαθήματος Προγραμματισμός ΙΙ (Δ. Σπινέλλης, ΟΠΑ), που βασίζονται στο Twitter Java Style Guide, με προσαρμογές για Spring Boot. Ό,τι σημειώνεται με **[CI]** ελέγχεται αυτόματα από Checkstyle/PMD/SpotBugs και σπάει το build.

---

## 1. Singleton

**Κανόνας:** singleton όπου είναι απαραίτητο, και στο Spring αυτό σημαίνει σχεδόν πάντα «άφησε τον container να το κάνει».

- Κάθε `@Service`, `@Repository`, `@RestController`, `@Component` και `@Configuration` είναι ήδη singleton (default scope). Ο container φτιάχνει **ένα** instance και το κάνει inject όπου χρειάζεται.
- **Μην** γράφεις κλασικό singleton (`private static INSTANCE` + `getInstance()`) σε Spring bean, γιατί:
  - κρύβει την εξάρτηση (παραβιάζει το D του SOLID),
  - δεν γίνεται mock στα tests,
  - είναι mutable static state **[CI: PMD MutableStaticState]**.
- Κοινόχρηστο αντικείμενο τρίτης βιβλιοθήκης (π.χ. `Clock`) → μέθοδος `@Bean` σε `@Configuration`:

```java
@Configuration
class TimeConfig {

    /** The single clock used for every time calculation, in the shop's time zone. */
    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Europe/Athens"));
    }
}
```

- Κλασικό singleton **μόνο** για κλάση εκτός Spring context που χρειάζεται πραγματικά ένα instance και είναι stateless ή immutable. Υλοποίηση με `enum` (thread-safe, ασφαλές σε serialization και reflection):

```java
/** Formats prices in euros using Greek conventions. */
public enum PriceFormatter {
    INSTANCE;

    /**
     * Formats an amount of cents as a euro string.
     *
     * @param amountCents the amount in cents; must not be negative
     * @return the formatted price, for example {@code "12,50 €"}
     */
    public String format(long amountCents) { ... }
}
```

- **Συνέπεια thread-safety:** ένα singleton bean εξυπηρετεί πολλά requests ταυτόχρονα, σε διαφορετικά threads. Γι' αυτό services και controllers έχουν **μόνο `private final` εξαρτήσεις**, ποτέ πεδία που αλλάζουν ανά request.

## 2. Ορατότητα (visibility)

- Πεδία: **πάντα `private`**, και `final` όπου γίνεται **[CI: Checkstyle VisibilityModifier, PMD ImmutableField]**.
- Μέθοδοι: **`private` εξ ορισμού**. `public` μόνο όσες καλούνται από άλλες κλάσεις. Βοηθητικές μέθοδοι μέσα στην κλάση είναι `private`.
- Κλάσεις: αν μια υλοποίηση χρησιμοποιείται μέσω public interface, η υλοποίηση είναι **package-private** (το Spring τη βρίσκει κανονικά):

```java
public interface BookingService { ... }          // used by the controller package

@Service
class DefaultBookingService implements BookingService { ... }  // hidden implementation
```

- JPA entities: `protected` no-arg constructor (τον απαιτεί η JPA), όχι `public`.
- JUnit 5: κλάσεις και μέθοδοι test **package-private** **[CI: PMD JUnit5TestShouldBePackagePrivate]**.
- Προσοχή με `@Transactional`: το Spring τυλίγει το bean σε proxy. Μια κλήση `this.method()` μέσα στην ίδια κλάση **παρακάμπτει** το proxy και τη συναλλαγή. Οι transactional μέθοδοι καλούνται από άλλο bean, άρα είναι public μέθοδοι του interface.
  - Εξαίρεση: ένα βοηθητικό package-private `@Component` που το χρησιμοποιούν μόνο services του ίδιου package (π.χ. `ScheduleProblemLoader`) μπορεί να έχει package-private transactional μέθοδο. Από το Spring 6 τα class-based (CGLIB) proxies την πιάνουν. Πρέπει όμως να υπάρχει test έξω από συναλλαγή test (`Propagation.NOT_SUPPORTED`) που αποδεικνύει ότι η συναλλαγή εφαρμόζεται (βλ. `CommittedEngineInputTest`).
- Αν κάτι γίνεται package-private μόνο για να το δει ένα test, γράψε σχόλιο `// Visible for testing.`. Προτίμησε όμως να το ελέγχεις μέσω του public API.

## 3. SOLID

| Αρχή | Στο project |
|---|---|
| **S**ingle Responsibility | Controller: μόνο HTTP (DTO ↔ service, status codes). Service: κανόνες κρατήσεων. Repository: βάση. `ReminderScheduler` ξεχωριστό από `BookingService`. |
| **O**pen/Closed | `NotificationSender` interface με `EmailNotificationSender`. Το SMS μπαίνει ως νέα υλοποίηση, χωρίς αλλαγή στον scheduler. |
| **L**iskov | Κάθε υλοποίηση τηρεί το συμβόλαιο του interface (π.χ. δεν πετάει `UnsupportedOperationException` για έγκυρη είσοδο). |
| **I**nterface Segregation | Μικρά, συγκεκριμένα interfaces αντί για ένα «God» interface. |
| **D**ependency Inversion | Τα services εξαρτώνται από interfaces (repositories, `NotificationSender`, `Clock`) που έρχονται μέσω constructor. |

- **Constructor injection πάντα**, ποτέ `@Autowired` σε πεδίο **[CI]**. Με έναν constructor δεν χρειάζεται καν `@Autowired`.
- Η κλάση παίρνει μόνο ό,τι χρειάζεται («take what you need, nothing more»). Αν ο constructor έχει πάνω από 5 παραμέτρους, η κλάση κάνει πολλά **[CI: ParameterNumber]**.
- Κλάσεις και μέθοδοι μικρές: μέθοδος έως 40 γραμμές, κυκλωματική πολυπλοκότητα έως 10 **[CI]**. Σύνθετα blocks γίνονται `private` helper μέθοδοι με όνομα που λέει τι κάνουν.

## 4. Νόμος του Demeter

Μια μέθοδος καλεί μεθόδους μόνο: του `this`, των παραμέτρων της, αντικειμένων που φτιάχνει η ίδια, και των πεδίων της. Όχι «train wrecks».

```java
// Bad: the controller knows the internal structure of Booking and Customer.
String phone = booking.getCustomer().getContact().getPhone();

// Good: ask the object for what you need.
String phone = booking.customerPhone();
```

- Δεν είναι παραβίαση: fluent builders, streams, και records/DTOs που είναι απλές δομές δεδομένων.
- Το PMD αναφέρει το LawOfDemeter ως **προειδοποίηση** (δεν σπάει το build). Την τελική κρίση την κάνει ο code-reviewer.

## 5. Σχόλια και Javadoc (στα αγγλικά)

- Javadoc σε **κάθε public κλάση/interface/record/enum** και **κάθε public μέθοδο και constructor** **[CI]**.
- Πρώτη πρόταση: περίληψη που τελειώνει σε τελεία. Όχι «This class...», «A class that...» **[CI: SummaryJavadoc]**.
- Το Javadoc λέει ό,τι **δεν** λέει η υπογραφή: συμπεριφορά, edge cases, μονάδες, χειρισμός `null`, πότε πετάει exception.
- `@param`, `@return`, `@throws` με ουσιαστική περιγραφή **[CI]**.
- **Όχι `@author`** (το git history δείχνει ποιος έγραψε τι) **[CI]**.
- Μέθοδοι `@Override` χωρίς Javadoc, εκτός αν η συμπεριφορά διαφέρει από το interface.
- Inline σχόλια: εξηγούν **γιατί**, όχι τι. Επαγγελματικός τόνος.
- `TODO(Skam): ...`, `FIXME(Skam): ...` πάντα με owner **[CI]**.

```java
/**
 * Decides whether a time slot can still be booked for a service.
 *
 * <p>Slots are half-open intervals {@code [start, end)}: a booking that ends at
 * 10:30 does not overlap one that starts at 10:30. Cancelled bookings are ignored.
 *
 * @param serviceId the id of the service being booked
 * @param start the requested start time, in the shop's time zone
 * @param durationMinutes the length of the appointment in minutes; must be positive
 * @return {@code true} if no active booking overlaps the requested slot
 * @throws IllegalArgumentException if {@code durationMinutes} is not positive
 */
public boolean isSlotAvailable(long serviceId, LocalDateTime start, int durationMinutes)
```

## 6. Μορφοποίηση και ονόματα

- 1TBS: `{` στην ίδια γραμμή, braces **πάντα**, ακόμα και σε μονογραμμικό `if` **[CI]**.
- Εσοχή 4 κενά, συνέχεια γραμμής 8, **όχι tabs**, όχι κενά στο τέλος γραμμής **[CI]**.
- Όριο **100 στήλες** **[CI]** (οι σημειώσεις προτείνουν να ακολουθείς τη σύμβαση του project, εδώ 100 λόγω των annotations του Spring).
- Αλυσίδες κλήσεων: μία κλήση ανά γραμμή, με την τελεία στην αρχή της γραμμής.
- `CamelCase` για τύπους, `camelCase` για μεταβλητές/μεθόδους, `UPPER_SNAKE` για σταθερές **[CI]**.
- Μονάδες στο όνομα: `durationMinutes`, `reminderLeadTimeHours`. Ή ακόμα καλύτερα τύπος με μονάδα: `Duration`.
- Όχι τύπος ή scope στο όνομα: `bookingsById`, όχι `bookingMap`. Όχι `mValue`, `_value` **[CI]**.
- Modifiers με τη σειρά του JLS: `private static final` **[CI]**.
- Ρητές παρενθέσεις όταν η σειρά πράξεων δεν είναι προφανής.
- `return condition;` αντί για `if (condition) return true; else return false;` **[CI]**.
- `100L`, όχι `100l` **[CI]**.
- Imports: χωρίς `*` **[CI]**. Σειρά: `java.*`/`javax.*`, κενή γραμμή, όλα τα άλλα, κενή γραμμή, `static` imports **[CI]**.

## 7. Τύποι, null, immutability

- Γενικοί τύποι σε δηλώσεις: `List<Booking>`, όχι `ArrayList<Booking>` **[CI: IllegalType, LooseCoupling]**.
- Όχι `Vector`, `Hashtable`, `StringBuffer` **[CI]**.
- Επιστροφές που μπορεί να λείπουν: `Optional<T>`, ποτέ `null`.
- Έλεγχος παραμέτρων στην αρχή των public μεθόδων και constructors: `Objects.requireNonNull(...)`, `IllegalArgumentException` με σαφές μήνυμα.
- DTOs ως `record` (immutable). Getters που επιστρέφουν συλλογές δίνουν αντίγραφο (`List.copyOf`).
- Όχι mutable static πεδία **[CI]**.
- `equals` και `hashCode` πάντα μαζί **[CI]**.
- Όχι περιττές μεταβλητές πριν το `return` **[CI]**, όχι dead code, όχι casts όπου δεν χρειάζονται.

## 8. Exceptions

- Ποτέ `catch (Exception e)`, `catch (Throwable t)`, `catch (RuntimeException e)` **[CI]**.
- Ποτέ άδειο `catch` **[CI]**.
- Ποτέ `throws Exception` **[CI]**. Custom exceptions που κρύβουν λεπτομέρειες υλοποίησης: `BookingConflictException` → 409, `ResourceNotFoundException` → 404, χαρτογραφημένες σε `@RestControllerAdvice`.
- Όταν τυλίγεις exception, κράτα την αιτία: `new StorageException("...", e)`.
- Πόροι με try-with-resources.

## 9. Χρόνος και tests

- **Ποτέ** `LocalDateTime.now()`, `Instant.now()`, `System.currentTimeMillis()`, `new Date()` χωρίς clock **[CI]**. Χρήση `LocalDateTime.now(clock)` με injected `Clock`. Στα tests: `Clock.fixed(...)`.
- Όχι `Thread.sleep` στα tests.
- Όχι τυχαία δεδομένα στα tests: σταθερά δεδομένα που καλύπτουν γνωστά edge cases.
- Όχι tests απόδοσης μέσα στα unit tests.
- Όχι `System.out.println`, όχι `printStackTrace` **[CI]**. Χρήση logger (SLF4J).

## 10. DRY

- Κάθε γνώση σε ένα σημείο: σταθερές για επαναλαμβανόμενες τιμές, κοινή λογική σε μία μέθοδο **[CI: CPD]**.
- Όχι πρόωρη βελτιστοποίηση: πρώτα η απλή, σωστή λύση.

---

## Ρυθμίσεις IntelliJ IDEA (ώστε να συμφωνεί με το CI)

1. **Settings → Editor → Code Style → Java**
   - Tabs and Indents: Indent 4, Continuation indent 8, όχι «Use tab character».
   - Wrapping and Braces: Hard wrap at 100.
   - Imports: «Class count to use import with '*'» και «Names count to use static import with '*'» = 999. Import layout: `java.*` και `javax.*`, κενή γραμμή, `all other imports`, κενή γραμμή, `import static all other imports`.
2. **Plugin CheckStyle-IDEA**: πρόσθεσε το `config/checkstyle/checkstyle.xml` για να βλέπεις τα λάθη πριν το push.
3. Πριν το commit: `mvn -B -ntp verify`.
