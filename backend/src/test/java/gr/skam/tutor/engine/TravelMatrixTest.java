package gr.skam.tutor.engine;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TravelMatrixTest {

    private static final long GALATSI = 1L;
    private static final long PATISIA = 2L;
    private static final long KYPSELI = 3L;

    @Test
    void travelIsZeroInsideARegionAndTheSameBothWays() {
        TravelMatrix travel = new TravelMatrix(List.of(new RegionTrip(PATISIA, GALATSI, 15)));

        assertThat(travel.minutes(GALATSI, GALATSI)).isZero();
        assertThat(travel.minutes(GALATSI, PATISIA)).isEqualTo(15);
        assertThat(travel.minutes(PATISIA, GALATSI)).isEqualTo(15);
    }

    @Test
    void anUnknownPairIsAnErrorNeverZero() {
        TravelMatrix travel = new TravelMatrix(List.of(new RegionTrip(PATISIA, GALATSI, 15)));

        assertThat(travel.knows(GALATSI, KYPSELI)).isFalse();
        assertThatThrownBy(() -> travel.minutes(GALATSI, KYPSELI))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aTripIsBetweenTwoRegionsAndGivenOnce() {
        RegionTrip trip = new RegionTrip(GALATSI, PATISIA, 15);
        RegionTrip reverse = new RegionTrip(PATISIA, GALATSI, 20);

        assertThatThrownBy(() -> new RegionTrip(GALATSI, GALATSI, 5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RegionTrip(GALATSI, PATISIA, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TravelMatrix(List.of(trip, reverse)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void matricesWithTheSameTripsAreEqualWhateverTheDirectionOrOrder() {
        TravelMatrix one = new TravelMatrix(List.of(new RegionTrip(GALATSI, PATISIA, 15),
                new RegionTrip(PATISIA, KYPSELI, 10)));
        TravelMatrix same = new TravelMatrix(List.of(new RegionTrip(KYPSELI, PATISIA, 10),
                new RegionTrip(PATISIA, GALATSI, 15)));
        TravelMatrix slower = new TravelMatrix(List.of(new RegionTrip(GALATSI, PATISIA, 20),
                new RegionTrip(PATISIA, KYPSELI, 10)));

        assertThat(one).isEqualTo(same).hasSameHashCodeAs(same).isNotEqualTo(slower);
    }
}
