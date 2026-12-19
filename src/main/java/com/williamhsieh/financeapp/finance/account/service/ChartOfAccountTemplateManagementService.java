package com.williamhsieh.financeapp.finance.account.service;

import java.util.List;
import java.util.Locale;
import java.time.LocalDateTime;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;

import com.williamhsieh.financeapp.finance.account.dto.response.ChartOfAccountTemplateResponse;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountTemplateRepository;
import com.williamhsieh.financeapp.identity.authorization.constant.PermissionCodes;
import com.williamhsieh.financeapp.identity.authorization.service.PermissionAccessPolicy;
import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.finance.account.dto.request.CreateChartOfAccountTemplateRequest;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplate;
import com.williamhsieh.financeapp.finance.account.constant.ChartOfAccountTemplateChangeTypeCodes;
import com.williamhsieh.financeapp.finance.account.model.ChartOfAccountTemplateSnapshot;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateChartOfAccountTemplateRequest;
import com.williamhsieh.financeapp.finance.account.constant.ChartOfAccountTemplateCodes;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateChartOfAccountTemplateStatusRequest;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountTemplateItemRepository;

@Service
public class ChartOfAccountTemplateManagementService {

    private final ChartOfAccountTemplateRepository chartOfAccountTemplateRepository;
    private final PermissionAccessPolicy permissionAccessPolicy;
    private final EntityManager entityManager;
    private final ChartOfAccountTemplateAuditService chartOfAccountTemplateAuditService;
    private final ChartOfAccountTemplateItemRepository chartOfAccountTemplateItemRepository;

    public ChartOfAccountTemplateManagementService(
        ChartOfAccountTemplateRepository chartOfAccountTemplateRepository,
        PermissionAccessPolicy permissionAccessPolicy,
        EntityManager entityManager,
        ChartOfAccountTemplateAuditService chartOfAccountTemplateAuditService,ChartOfAccountTemplateItemRepository chartOfAccountTemplateItemRepository

    ) {
        this.chartOfAccountTemplateRepository = chartOfAccountTemplateRepository;
        this.permissionAccessPolicy = permissionAccessPolicy;
        this.entityManager = entityManager;
        this.chartOfAccountTemplateAuditService = chartOfAccountTemplateAuditService;
        this.chartOfAccountTemplateItemRepository = chartOfAccountTemplateItemRepository;
    }

    @Transactional(readOnly = true)
    public List<ChartOfAccountTemplateResponse> getChartOfAccountTemplates(
        Long userId
    ) {
        permissionAccessPolicy.requirePermission(
            userId,
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_READ
        );

        return chartOfAccountTemplateRepository
            .findAllByDeletedDateIsNullOrderByCodeAsc()
            .stream()
            .map(ChartOfAccountTemplateResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public ChartOfAccountTemplateResponse getChartOfAccountTemplate(
        Long userId,
        Long templateId
    ) {
        permissionAccessPolicy.requirePermission(
            userId,
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_READ
        );

        return chartOfAccountTemplateRepository
            .findByIdAndDeletedDateIsNull(templateId)
            .map(ChartOfAccountTemplateResponse::from)
            .orElseThrow(() ->
                new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND",
                    "找不到指定的會計科目範本"
                )
            );
    }

    @Transactional
    public ChartOfAccountTemplateResponse createChartOfAccountTemplate(
        Long userId,
        CreateChartOfAccountTemplateRequest request
    ) {
        permissionAccessPolicy.requirePermission(
            userId,
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_CREATE
        );

        String code = request.code()
            .strip()
            .toUpperCase(Locale.ROOT);

        if (chartOfAccountTemplateRepository.existsByCode(code)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CHART_OF_ACCOUNT_TEMPLATE_CODE_ALREADY_EXISTS",
                "已存在相同代碼的會計科目範本"
            );
        }

        String name = request.name().strip();

        String note = request.note();
        note = note == null || note.isBlank()
            ? null
            : note.strip();

        ChartOfAccountTemplate chartOfAccountTemplate =
            new ChartOfAccountTemplate(
                code,
                name,
                note
            );

        ChartOfAccountTemplate savedChartOfAccountTemplate =
            chartOfAccountTemplateRepository.saveAndFlush(
                chartOfAccountTemplate
            );

        entityManager.refresh(savedChartOfAccountTemplate);

        ChartOfAccountTemplateSnapshot newSnapshot =
            ChartOfAccountTemplateSnapshot.from(
                savedChartOfAccountTemplate
            );

        chartOfAccountTemplateAuditService.recordChange(
            savedChartOfAccountTemplate,
            ChartOfAccountTemplateChangeTypeCodes.CREATED,
            userId,
            null,
            newSnapshot
        );

        return ChartOfAccountTemplateResponse.from(
            savedChartOfAccountTemplate
        );
    }

    @Transactional
    public ChartOfAccountTemplateResponse updateChartOfAccountTemplate(
        Long userId,
        Long templateId,
        UpdateChartOfAccountTemplateRequest request
    ) {
        permissionAccessPolicy.requirePermission(
            userId,
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_UPDATE
        );

        ChartOfAccountTemplate chartOfAccountTemplate =
            chartOfAccountTemplateRepository
                .findByIdAndDeletedDateIsNull(templateId)
                .orElseThrow(() -> new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND",
                    "找不到指定的會計科目範本"
                ));

        String name = request.name().strip();

        String note = request.note();
        note = note == null || note.isBlank()
            ? null
            : note.strip();

        ChartOfAccountTemplateSnapshot previousSnapshot =
            ChartOfAccountTemplateSnapshot.from(
                chartOfAccountTemplate
            );

        chartOfAccountTemplate.update(name, note);

        chartOfAccountTemplateRepository.flush();

        entityManager.refresh(chartOfAccountTemplate);

        ChartOfAccountTemplateSnapshot newSnapshot =
            ChartOfAccountTemplateSnapshot.from(
                chartOfAccountTemplate
            );

        chartOfAccountTemplateAuditService.recordChange(
            chartOfAccountTemplate,
            ChartOfAccountTemplateChangeTypeCodes.UPDATED,
            userId,
            previousSnapshot,
            newSnapshot
        );

        return ChartOfAccountTemplateResponse.from(
            chartOfAccountTemplate
        );
    }

    @Transactional
    public ChartOfAccountTemplateResponse updateChartOfAccountTemplateStatus(
        Long userId,
        Long templateId,
        UpdateChartOfAccountTemplateStatusRequest request
    ) {
        permissionAccessPolicy.requirePermission(
            userId,
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE
        );

        ChartOfAccountTemplate chartOfAccountTemplate =
            chartOfAccountTemplateRepository
                .findByIdAndDeletedDateIsNull(templateId)
                .orElseThrow(() -> new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND",
                    "找不到指定的會計科目範本"
                ));

        boolean active = request.active();

        ChartOfAccountTemplateSnapshot previousSnapshot =
            ChartOfAccountTemplateSnapshot.from(
                chartOfAccountTemplate
            );

        // 狀態相同時，不執行重複異動。
        if (chartOfAccountTemplate.isActive() == active) {
            return ChartOfAccountTemplateResponse.from(
                chartOfAccountTemplate
            );
        }

        if (active) {
            chartOfAccountTemplate.activate();
        } else {

            if (ChartOfAccountTemplateCodes.BASIC.equals(
                chartOfAccountTemplate.getCode()
            )) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "DEFAULT_CHART_OF_ACCOUNT_TEMPLATE_CANNOT_BE_DEACTIVATED",
                    "預設會計科目範本不可停用"
                );
            }

            chartOfAccountTemplate.deactivate();
        }

        ChartOfAccountTemplateSnapshot newSnapshot =
            ChartOfAccountTemplateSnapshot.from(
                chartOfAccountTemplate
            );

        String changeTypeCode = active
            ? ChartOfAccountTemplateChangeTypeCodes.REACTIVATED
            : ChartOfAccountTemplateChangeTypeCodes.DEACTIVATED;

        chartOfAccountTemplateAuditService.recordChange(
            chartOfAccountTemplate,
            changeTypeCode,
            userId,
            previousSnapshot,
            newSnapshot
        );

        entityManager.flush();
        entityManager.refresh(chartOfAccountTemplate);

        return ChartOfAccountTemplateResponse.from(
            chartOfAccountTemplate
        );
    }

    @Transactional
    public void softDeleteChartOfAccountTemplate(
        Long userId,
        Long templateId
    ) {
        permissionAccessPolicy.requirePermission(
            userId,
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_DELETE
        );

        ChartOfAccountTemplate chartOfAccountTemplate =
            chartOfAccountTemplateRepository
                .findByIdAndDeletedDateIsNull(templateId)
                .orElseThrow(() -> new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND",
                    "找不到指定的會計科目範本"
                ));

        if (ChartOfAccountTemplateCodes.BASIC.equals(
            chartOfAccountTemplate.getCode()
        )) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "DEFAULT_CHART_OF_ACCOUNT_TEMPLATE_CANNOT_BE_DELETED",
                "預設會計科目範本不可刪除"
            );
        }

        if (chartOfAccountTemplate.isActive()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CHART_OF_ACCOUNT_TEMPLATE_STILL_ACTIVE",
                "請先停用會計科目範本再進行刪除"
            );
        }

        if (chartOfAccountTemplateItemRepository
            .existsByChartOfAccountTemplate_IdAndDeletedDateIsNull(
                templateId
            )) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CHART_OF_ACCOUNT_TEMPLATE_HAS_ITEMS",
                "此會計科目範本仍包含未刪除的科目明細"
            );
        }

        ChartOfAccountTemplateSnapshot previousSnapshot =
            ChartOfAccountTemplateSnapshot.from(
                chartOfAccountTemplate
            );

        chartOfAccountTemplate.softDelete(LocalDateTime.now());

        ChartOfAccountTemplateSnapshot newSnapshot =
            ChartOfAccountTemplateSnapshot.from(
                chartOfAccountTemplate
            );

        chartOfAccountTemplateAuditService.recordChange(
            chartOfAccountTemplate,
            ChartOfAccountTemplateChangeTypeCodes.DELETED,
            userId,
            previousSnapshot,
            newSnapshot
        );

        entityManager.flush();
    }
}
