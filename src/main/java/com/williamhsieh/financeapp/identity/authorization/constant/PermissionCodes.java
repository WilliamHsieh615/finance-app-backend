package com.williamhsieh.financeapp.identity.authorization.constant;

public final class PermissionCodes {

    private PermissionCodes() {
    }

    /*
     * USER
     */
    public static final String PROFILE_READ_SELF =
        "PROFILE_READ_SELF";

    public static final String PROFILE_UPDATE_SELF =
        "PROFILE_UPDATE_SELF";

    /*
     * USER_MANAGEMENT
     */
    public static final String USER_READ =
        "USER_READ";

    public static final String USER_STATUS_UPDATE =
        "USER_STATUS_UPDATE";

    public static final String USER_DELETE =
        "USER_DELETE";

    public static final String USER_READ_DELETED =
        "USER_READ_DELETED";

    public static final String USER_RESTORE =
        "USER_RESTORE";

    /*
     * AUTHORIZATION
     */
    public static final String ROLE_READ =
        "ROLE_READ";

    public static final String ROLE_ASSIGN =
        "ROLE_ASSIGN";

    public static final String ROLE_CREATE =
        "ROLE_CREATE";

    public static final String ROLE_UPDATE =
        "ROLE_UPDATE";

    public static final String ROLE_DELETE =
        "ROLE_DELETE";

    public static final String PERMISSION_READ =
        "PERMISSION_READ";

    public static final String ROLE_PERMISSION_MANAGE =
        "ROLE_PERMISSION_MANAGE";

    public static final String PERMISSION_MANAGE =
        "PERMISSION_MANAGE";

    /*
     * WORKSPACE_MANAGEMENT
     */
    public static final String WORKSPACE_CREATE =
        "WORKSPACE_CREATE";

    public static final String WORKSPACE_ADMIN_READ =
        "WORKSPACE_ADMIN_READ";

    public static final String WORKSPACE_ADMIN_UPDATE =
        "WORKSPACE_ADMIN_UPDATE";

    public static final String WORKSPACE_ADMIN_STATUS_UPDATE =
        "WORKSPACE_ADMIN_STATUS_UPDATE";

    public static final String WORKSPACE_ADMIN_DELETE =
        "WORKSPACE_ADMIN_DELETE";

    public static final String WORKSPACE_ADMIN_RESTORE =
        "WORKSPACE_ADMIN_RESTORE";

    /*
     * WORKSPACE_AUTHORIZATION
     */
    public static final String WORKSPACE_ROLE_READ =
        "WORKSPACE_ROLE_READ";

    public static final String WORKSPACE_ROLE_CREATE =
        "WORKSPACE_ROLE_CREATE";

    public static final String WORKSPACE_ROLE_UPDATE =
        "WORKSPACE_ROLE_UPDATE";

    public static final String WORKSPACE_ROLE_DELETE =
        "WORKSPACE_ROLE_DELETE";

    public static final String WORKSPACE_PERMISSION_READ =
        "WORKSPACE_PERMISSION_READ";

    public static final String WORKSPACE_PERMISSION_MANAGE =
        "WORKSPACE_PERMISSION_MANAGE";

    public static final String WORKSPACE_ROLE_PERMISSION_MANAGE =
        "WORKSPACE_ROLE_PERMISSION_MANAGE";

    /*
     * ACCOUNTING_DEFINITION
     */
    public static final String ACCOUNT_CLASS_READ =
        "ACCOUNT_CLASS_READ";

    public static final String ACCOUNT_CLASS_MANAGE =
        "ACCOUNT_CLASS_MANAGE";

    public static final String NORMAL_BALANCE_TYPE_READ =
        "NORMAL_BALANCE_TYPE_READ";

    /*
     * CHART_OF_ACCOUNT_TEMPLATE
     */
    public static final String CHART_OF_ACCOUNT_TEMPLATE_READ =
        "CHART_OF_ACCOUNT_TEMPLATE_READ";

    public static final String CHART_OF_ACCOUNT_TEMPLATE_CREATE =
        "CHART_OF_ACCOUNT_TEMPLATE_CREATE";

    public static final String CHART_OF_ACCOUNT_TEMPLATE_UPDATE =
        "CHART_OF_ACCOUNT_TEMPLATE_UPDATE";

    public static final String CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE =
        "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE";

    public static final String CHART_OF_ACCOUNT_TEMPLATE_DELETE =
        "CHART_OF_ACCOUNT_TEMPLATE_DELETE";

    public static final String CHART_OF_ACCOUNT_TEMPLATE_ITEM_CREATE =
        "CHART_OF_ACCOUNT_TEMPLATE_ITEM_CREATE";

    public static final String CHART_OF_ACCOUNT_TEMPLATE_ITEM_UPDATE =
        "CHART_OF_ACCOUNT_TEMPLATE_ITEM_UPDATE";

    public static final String CHART_OF_ACCOUNT_TEMPLATE_ITEM_STATUS_UPDATE =
        "CHART_OF_ACCOUNT_TEMPLATE_ITEM_STATUS_UPDATE";

    public static final String CHART_OF_ACCOUNT_TEMPLATE_ITEM_DELETE =
        "CHART_OF_ACCOUNT_TEMPLATE_ITEM_DELETE";

    public static final String CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ =
        "CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ";

    /*
     * CATEGORY_DEFINITION
     */
    public static final String CATEGORY_TYPE_READ =
        "CATEGORY_TYPE_READ";

    public static final String CATEGORY_GROUP_READ =
        "CATEGORY_GROUP_READ";

    public static final String CATEGORY_GROUP_CREATE =
        "CATEGORY_GROUP_CREATE";

    public static final String CATEGORY_GROUP_UPDATE =
        "CATEGORY_GROUP_UPDATE";

    public static final String CATEGORY_GROUP_STATUS_UPDATE =
        "CATEGORY_GROUP_STATUS_UPDATE";

    public static final String CATEGORY_GROUP_DELETE =
        "CATEGORY_GROUP_DELETE";

    public static final String CATEGORY_READ =
        "CATEGORY_READ";

    public static final String CATEGORY_CREATE =
        "CATEGORY_CREATE";

    public static final String CATEGORY_UPDATE =
        "CATEGORY_UPDATE";

    public static final String CATEGORY_STATUS_UPDATE =
        "CATEGORY_STATUS_UPDATE";

    public static final String CATEGORY_DELETE =
        "CATEGORY_DELETE";

    /*
     * FINANCE_REFERENCE_DATA
     */
    public static final String LEDGER_TYPE_READ =
        "LEDGER_TYPE_READ";

    public static final String LEDGER_TYPE_MANAGE =
        "LEDGER_TYPE_MANAGE";

    public static final String ACCOUNT_TYPE_READ =
        "ACCOUNT_TYPE_READ";

    public static final String ACCOUNT_TYPE_MANAGE =
        "ACCOUNT_TYPE_MANAGE";

    public static final String TRANSACTION_TYPE_READ =
        "TRANSACTION_TYPE_READ";

    public static final String TRANSACTION_TYPE_MANAGE =
        "TRANSACTION_TYPE_MANAGE";

    public static final String TRANSACTION_SOURCE_TYPE_READ =
        "TRANSACTION_SOURCE_TYPE_READ";

    public static final String TRANSACTION_SOURCE_TYPE_MANAGE =
        "TRANSACTION_SOURCE_TYPE_MANAGE";

    public static final String TRANSACTION_STATUS_READ =
        "TRANSACTION_STATUS_READ";

    public static final String TRANSACTION_STATUS_MANAGE =
        "TRANSACTION_STATUS_MANAGE";
}
