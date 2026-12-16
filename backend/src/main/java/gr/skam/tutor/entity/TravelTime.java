package gr.skam.tutor.entity;

import java.util.Objects;
import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * The teacher's average travel time between two regions, the same in both directions.
 *
 * <p>Each pair is stored once, with the region of the smaller id first; the constructor
 * puts the pair in that order, so callers may pass the regions either way. Travel inside one
 * region counts as zero minutes and is never stored.
 */
@Entity
@Table(name = "travel_time")
public class TravelTime {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Teacher teacher;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "from_region_id", nullable = false)
    private Region fromRegion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_region_id", nullable = false)
    private Region toRegion;

    @Column(name = "minutes", nullable = false)
    private int minutes;

    /** Required by JPA, which instantiates entities through reflection. */
    protected TravelTime() {
    }

    /**
     * Creates a travel time that is not yet saved.
     *
     * @param teacher the teacher who travels
     * @param one one of the two regions; must already be saved (it has an id)
     * @param other the other region; saved and different from {@code one}
     * @param minutes the average travel time in minutes (1-180, checked by the service and
     *                the database)
     * @throws NullPointerException if any reference argument is {@code null}, or a region has
     *                              not been saved yet (it has no id)
     * @throws IllegalArgumentException if both regions are the same
     */
    public TravelTime(Teacher teacher, Region one, Region other, int minutes) {
        this.teacher = Objects.requireNonNull(teacher, "teacher");
        Long oneId = Objects.requireNonNull(one.getId(), "region one must be saved first");
        Long otherId = Objects.requireNonNull(other.getId(), "region other must be saved first");
        int order = oneId.compareTo(otherId);
        if (order == 0) {
            throw new IllegalArgumentException("Travel inside one region is not stored");
        }
        this.fromRegion = order < 0 ? one : other;
        this.toRegion = order < 0 ? other : one;
        this.minutes = minutes;
    }

    public Long getId() {
        return id;
    }

    public Region getFromRegion() {
        return fromRegion;
    }

    public Region getToRegion() {
        return toRegion;
    }

    /**
     * Returns the id of the region with the smaller id.
     *
     * @return the region id; reading it does not load a lazy region
     */
    public Long getFromRegionId() {
        return fromRegion.getId();
    }

    /**
     * Returns the id of the region with the larger id.
     *
     * @return the region id; reading it does not load a lazy region
     */
    public Long getToRegionId() {
        return toRegion.getId();
    }

    public int getMinutes() {
        return minutes;
    }

    /**
     * Returns the ids of the two regions as an unordered pair, for lookups that must not
     * depend on direction.
     *
     * @return a set of exactly two region ids
     */
    public Set<Long> regionIds() {
        return Set.of(fromRegion.getId(), toRegion.getId());
    }
}
