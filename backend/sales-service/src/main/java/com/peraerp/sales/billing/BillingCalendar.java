package com.peraerp.sales.billing;

import com.peraerp.platform.domain.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/** Días en los que se factura a un grupo de clientes: de la semana o del mes, nunca los dos. */
@Entity
@Table(name = "billing_calendars")
public class BillingCalendar extends CompanyScopedEntity {
    @Column(nullable = false, length = 80)
    private String name;
    @Column(name = "week_days", nullable = false, length = 20)
    private String weekDays = "";
    @Column(name = "month_days", nullable = false, length = 100)
    private String monthDays = "";
    @Column(nullable = false)
    private boolean active = true;

    protected BillingCalendar() {}

    public BillingCalendar(UUID companyId) { super(companyId); }

    public void update(String name, Collection<Integer> weekDays, Collection<Integer> monthDays, boolean active) {
        this.name = name;
        this.weekDays = join(weekDays);
        this.monthDays = join(monthDays);
        this.active = active;
    }

    /** Último día de facturación hasta la fecha dada, incluida. */
    public LocalDate lastBillingDay(LocalDate through) {
        LocalDate day = through;
        while (!bills(day)) day = day.minusDays(1);
        return day;
    }

    private boolean bills(LocalDate day) {
        if (!weekDays.isEmpty()) return getWeekDays().contains(day.getDayOfWeek().getValue());
        List<Integer> days = getMonthDays();
        // Un calendario del día 31 también factura en los meses más cortos: el último día.
        return days.contains(day.getDayOfMonth()) || (day.getDayOfMonth() == day.lengthOfMonth()
                && days.stream().anyMatch(value -> value > day.lengthOfMonth()));
    }

    private static String join(Collection<Integer> days) {
        return days == null ? "" : days.stream().distinct().sorted().map(String::valueOf).collect(Collectors.joining(","));
    }

    private static List<Integer> split(String days) {
        return days.isEmpty() ? List.of() : Arrays.stream(days.split(",")).map(Integer::valueOf).toList();
    }

    public String getName() { return name; }
    public List<Integer> getWeekDays() { return split(weekDays); }
    public List<Integer> getMonthDays() { return split(monthDays); }
    public boolean isActive() { return active; }
}
