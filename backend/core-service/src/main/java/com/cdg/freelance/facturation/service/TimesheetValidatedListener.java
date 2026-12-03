package com.cdg.freelance.facturation.service;

import com.cdg.freelance.timesheet.event.TimesheetValidatedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class TimesheetValidatedListener {

    private final PvService pvService;

    TimesheetValidatedListener(PvService pvService) {
        this.pvService = pvService;
    }

    // Écoute synchrone : le PV est créé dans la même transaction que la validation.
    @EventListener
    void onTimesheetValidated(TimesheetValidatedEvent event) {
        pvService.generatePv(event.timesheet(), event.tjmApplique());
    }
}
