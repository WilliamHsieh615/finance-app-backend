package com.williamhsieh.financeapp.finance.ledger.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.williamhsieh.financeapp.finance.ledger.dto.response.LedgerTypeOptionResponse;
import com.williamhsieh.financeapp.finance.ledger.service.LedgerTypeQueryService;

@RestController
@RequestMapping("/api/v1/ledger-types")
public class LedgerTypeController {

    private final LedgerTypeQueryService
        ledgerTypeQueryService;

    public LedgerTypeController(
        LedgerTypeQueryService ledgerTypeQueryService
    ) {
        this.ledgerTypeQueryService =
            ledgerTypeQueryService;
    }

    @GetMapping
    public ResponseEntity<
        List<LedgerTypeOptionResponse>
    > getLedgerTypes() {

        return ResponseEntity.ok(
            ledgerTypeQueryService
                .getActiveLedgerTypes()
        );
    }
}
