package com.williamhsieh.financeapp.reference.currency.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.reference.currency.entity.Currency;

public interface CurrencyRepository
    extends JpaRepository<Currency, Long> {

    Optional<Currency>
        findByIdAndDeletedDateIsNull(
            Long id
        );

    Optional<Currency>
        findByCodeIgnoreCaseAndDeletedDateIsNull(
            String code
        );

    List<Currency>
        findAllByDeletedDateIsNullOrderByCodeAsc();
}
