package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.OwnRegion;
import gr.skam.tutor.dto.RegionInput;
import gr.skam.tutor.dto.TravelTimeInput;
import gr.skam.tutor.dto.TravelTimesInput;
import gr.skam.tutor.exception.RegionInUseException;
import gr.skam.tutor.exception.RegionUse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/** What keeps a region, and what goes with it. */
@DataJpaTest
@Import(ServiceTestConfig.class)
class RegionRemovalTest {

    private static final String GALATSI = "Γαλάτσι";
    private static final String KYPSELI = "Κυψέλη";
    private static final String STAVROS = "Σταυρός";

    private final RegionService service;
    private final StudentFixtures fixtures;
    private final TravelService travel;
    private final FormLinkService forms;

    private Long teacherId;

    RegionRemovalTest(RegionService service, StudentFixtures fixtures, TravelService travel,
            FormLinkService forms) {
        this.service = service;
        this.fixtures = fixtures;
        this.travel = travel;
        this.forms = forms;
    }

    @BeforeEach
    void createTeacher() {
        teacherId = fixtures.teacher("maria@example.gr");
    }

    private RegionUse refusal(Long regionId) {
        RegionInUseException refused = catchThrowableOfType(RegionInUseException.class,
                () -> service.remove(teacherId, regionId));
        assertThat(refused).isNotNull();
        assertThat(service.regions(teacherId)).extracting(OwnRegion::id).contains(regionId);
        return refused.getUse();
    }

    @Test
    void aRegionWhereStudentsLiveStaysAndTheirNamesAreTold() {
        Long subject = fixtures.subject(teacherId, "Αρχαία");
        fixtures.studentTaking(teacherId, subject, "zoe@example.gr", KYPSELI);
        fixtures.studentTaking(teacherId, subject, "anna@example.gr", KYPSELI);

        assertThat(refusal(fixtures.regionId(KYPSELI))).isEqualTo(new RegionUse(
                List.of("Μαθητής anna@example.gr", "Μαθητής zoe@example.gr"),
                false, false, false));
    }

    @Test
    void theRegionOfTheSchoolStaysUntilTheTeacherLeavesIt() {
        fixtures.standardSetup(teacherId);
        Long galatsi = fixtures.regionId(GALATSI);

        assertThat(refusal(galatsi)).isEqualTo(new RegionUse(List.of(), true, false, false));

        fixtures.leaveTheSchool(teacherId);
        service.remove(teacherId, galatsi);
        assertThat(service.regions(teacherId)).extracting(OwnRegion::id).doesNotContain(galatsi);
    }

    @Test
    void theLastRegionStaysWhileTheFormIsOpen() {
        List<OwnRegion> all = service.regions(teacherId);
        all.subList(1, all.size()).forEach(region -> service.remove(teacherId, region.id()));
        Long last = all.getFirst().id();
        forms.accept(teacherId, true);

        assertThat(refusal(last)).isEqualTo(new RegionUse(List.of(), false, false, true));

        forms.accept(teacherId, false);
        service.remove(teacherId, last);
        assertThat(service.regions(teacherId)).isEmpty();
    }

    @Test
    void itsTripsGoWithItAndTheOthersStay() {
        Long stavros = service.add(teacherId, new RegionInput(STAVROS)).id();
        TravelTimeInput kept = new TravelTimeInput(fixtures.regionId(GALATSI),
                fixtures.regionId(KYPSELI), 20);
        travel.replaceTravelTimes(teacherId, new TravelTimesInput(List.of(kept,
                new TravelTimeInput(stavros, fixtures.regionId(GALATSI), 30),
                new TravelTimeInput(fixtures.regionId(KYPSELI), stavros, 35))));

        service.remove(teacherId, stavros);

        assertThat(travel.travelTimes(teacherId).travelTimes()).containsExactly(kept);
        // The region itself is gone too: the same name makes a new one.
        assertThat(service.add(teacherId, new RegionInput(STAVROS)).id()).isNotEqualTo(stavros);
    }
}
