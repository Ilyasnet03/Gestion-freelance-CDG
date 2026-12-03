package com.cdg.freelance.timesheet.event;

import com.cdg.freelance.timesheet.entity.Timesheet;

import java.math.BigDecimal;

/** Publié quand une feuille de temps est validée ; consommé de façon synchrone par la facturation. */
public record TimesheetValidatedEvent(Timesheet timesheet, BigDecimal tjmApplique) {
}
