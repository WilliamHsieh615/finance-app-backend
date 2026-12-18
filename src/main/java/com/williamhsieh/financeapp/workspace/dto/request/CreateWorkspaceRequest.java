package com.williamhsieh.financeapp.workspace.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateWorkspaceRequest(

    @NotBlank(message = "工作區類型不可為空")
    @Size(max = 50, message = "工作區類型代碼不可超過 50 個字元")
    String workspaceTypeCode,

    @NotBlank(message = "工作區名稱不可為空")
    @Size(max = 100, message = "工作區名稱不可超過 100 個字元")
    String name,

    @Size(max = 255, message = "工作區備註不可超過 255 個字元")
    String note

) {
}
