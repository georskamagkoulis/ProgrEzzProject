package gr.skam.tutor.entity;

import java.time.DayOfWeek;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Stores a {@link DayOfWeek} as its ISO-8601 number, 1 = Monday to 7 = Sunday.
 *
 * <p>A number, not the enum name, so that {@code ORDER BY day_of_week} sorts Monday first;
 * by name, FRIDAY would come before MONDAY. JPA's ordinal mapping is not used because it
 * starts at 0 and depends on the declaration order of the enum.
 */
@Converter
class DayOfWeekConverter implements AttributeConverter<DayOfWeek, Integer> {

    @Override
    public Integer convertToDatabaseColumn(DayOfWeek day) {
        return day == null ? null : day.getValue();
    }

    @Override
    public DayOfWeek convertToEntityAttribute(Integer value) {
        return value == null ? null : DayOfWeek.of(value);
    }
}
