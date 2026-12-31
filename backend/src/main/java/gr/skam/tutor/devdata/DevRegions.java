package gr.skam.tutor.devdata;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import gr.skam.tutor.dto.RegionInput;
import gr.skam.tutor.dto.TravelTimeInput;
import gr.skam.tutor.dto.TravelTimesInput;
import gr.skam.tutor.service.RegionService;
import gr.skam.tutor.service.TravelService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** The five neighbouring regions of the dev teacher, and the trips between them. */
@Component
@Profile("dev")
class DevRegions {

    static final String GALATSI = "Γαλάτσι";
    static final String PATISIA = "Πατήσια";
    static final String KYPSELI = "Κυψέλη";
    static final String NEA_IONIA = "Νέα Ιωνία";
    static final String NEO_IRAKLEIO = "Νέο Ηράκλειο";

    /** Average minutes by car between the regions, every pair once. */
    private static final List<Trip> TRIPS = List.of(
            new Trip(GALATSI, PATISIA, 15),
            new Trip(GALATSI, KYPSELI, 20),
            new Trip(GALATSI, NEA_IONIA, 15),
            new Trip(GALATSI, NEO_IRAKLEIO, 20),
            new Trip(PATISIA, KYPSELI, 10),
            new Trip(PATISIA, NEA_IONIA, 15),
            new Trip(PATISIA, NEO_IRAKLEIO, 20),
            new Trip(KYPSELI, NEA_IONIA, 20),
            new Trip(KYPSELI, NEO_IRAKLEIO, 25),
            new Trip(NEA_IONIA, NEO_IRAKLEIO, 10));

    private final RegionService regions;
    private final TravelService travel;

    DevRegions(RegionService regions, TravelService travel) {
        this.regions = regions;
        this.travel = travel;
    }

    /**
     * Gives the teacher the regions and the travel times, through the real services.
     *
     * @return the ids of the regions by name
     */
    Map<String, Long> load(Long teacherId) {
        Map<String, Long> ids = new HashMap<>();
        for (String name : List.of(GALATSI, PATISIA, KYPSELI, NEA_IONIA, NEO_IRAKLEIO)) {
            ids.put(name, regions.add(teacherId, new RegionInput(name)).id());
        }
        travel.replaceTravelTimes(teacherId, new TravelTimesInput(TRIPS.stream()
                .map(trip -> new TravelTimeInput(ids.get(trip.region()),
                        ids.get(trip.otherRegion()), trip.minutes()))
                .toList()));
        return ids;
    }

    /** A travel time between two regions, by region name. */
    private record Trip(String region, String otherRegion, int minutes) {
    }
}
