package gr.skam.tutor.entity;

import java.time.DayOfWeek;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/** On which days a teacher would like to have lessons in a region; one for each region. */
@Entity
@Table(name = "region_wish")
public class RegionWish {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "teacher_id", nullable = false, updatable = false)
    private Long teacherId;

    // The id only: the database lets it be one of the teacher's regions and no other.
    @Column(name = "region_id", nullable = false, updatable = false)
    private Long regionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "days_rule", nullable = false, updatable = false, length = 10)
    private WishedDays rule;

    @ElementCollection
    @CollectionTable(name = "region_wish_day",
            joinColumns = @JoinColumn(name = "region_wish_id"))
    @Column(name = "day_of_week", nullable = false)
    @Convert(converter = DayOfWeekConverter.class)
    private Set<DayOfWeek> days;

    /** Required by JPA, which instantiates entities through reflection. */
    protected RegionWish() {
    }

    /**
     * Creates a wish that is not yet saved.
     *
     * @param teacherId the teacher
     * @param regionId one of the regions the teacher works in
     * @param rule whether the days are the only ones, or the ones to avoid
     * @param days the days; a day given twice counts once
     * @throws NullPointerException if an argument or a day is {@code null}
     * @throws IllegalArgumentException if there are no days, or all seven: such a wish says
     *         nothing, or forbids the region
     */
    public RegionWish(Long teacherId, Long regionId, WishedDays rule,
            Collection<DayOfWeek> days) {
        this.teacherId = Objects.requireNonNull(teacherId, "teacherId");
        this.regionId = Objects.requireNonNull(regionId, "regionId");
        this.rule = Objects.requireNonNull(rule, "rule");
        this.days = new TreeSet<>(days);
        if (this.days.isEmpty() || this.days.size() == DayOfWeek.values().length) {
            throw new IllegalArgumentException("not some of the days: " + days);
        }
    }

    public Long getId() {
        return id;
    }

    public Long getRegionId() {
        return regionId;
    }

    public WishedDays getRule() {
        return rule;
    }

    /**
     * Returns the days, Monday first.
     *
     * @return an unmodifiable copy
     */
    public List<DayOfWeek> getDays() {
        return days.stream().sorted().toList();
    }
}
