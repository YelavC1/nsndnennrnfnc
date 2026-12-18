package com.exteragram.messenger.plugins;

/** Constants required by the pinned Python SDK. This class belongs to the test harness only. */
public final class PluginsConstants {
    private PluginsConstants() {}
    public static final String APP_START = "app_start";
    public static final String APP_STOP = "app_stop";
    public static final String APP_PAUSE = "app_pause";
    public static final String APP_RESUME = "app_resume";
    public static final String SEND_MESSAGE_HOOK = "send_message_hook";

    public static final class Strategy {
        public static final String CANCEL = "CANCEL";
        public static final String DEFAULT = "DEFAULT";
        public static final String MODIFY = "MODIFY";
        public static final String MODIFY_FINAL = "MODIFY_FINAL";
    }
    public static final class HookFilterTypes {
        public static final String RESULT_IS_NULL = "result_is_null";
        public static final String RESULT_IS_TRUE = "result_is_true";
        public static final String RESULT_IS_FALSE = "result_is_false";
        public static final String RESULT_NOT_NULL = "result_not_null";
        public static final String RESULT_IS_INSTANCE_OF = "result_is_instance_of";
        public static final String RESULT_EQUAL = "result_equal";
        public static final String RESULT_NOT_EQUAL = "result_not_equal";
        public static final String ARGUMENT_IS_NULL = "argument_is_null";
        public static final String ARGUMENT_IS_TRUE = "argument_is_true";
        public static final String ARGUMENT_IS_FALSE = "argument_is_false";
        public static final String ARGUMENT_NOT_NULL = "argument_not_null";
        public static final String ARGUMENT_IS_INSTANCE_OF = "argument_is_instance_of";
        public static final String ARGUMENT_EQUAL = "argument_equal";
        public static final String ARGUMENT_NOT_EQUAL = "argument_not_equal";
        public static final String CONDITION = "condition";
        public static final String OR = "or";
    }
    public static final class MenuItemTypes {
        public static final String MESSAGE_CONTEXT_MENU = "message_context_menu";
        public static final String DRAWER_MENU = "drawer_menu";
        public static final String MAIN_MENU = "main_menu";
        public static final String CHAT_ACTION_MENU = "chat_action_menu";
        public static final String PROFILE_ACTION_MENU = "profile_action_menu";
    }
    public static final class MenuItemProperties {
        public static final String MENU_TYPE = "menu_type";
        public static final String ITEM_ID = "item_id";
        public static final String TEXT = "text";
        public static final String SUBTEXT = "subtext";
        public static final String ICON = "icon";
        public static final String ON_CLICK = "on_click";
        public static final String ON_LONG_CLICK = "on_long_click";
        public static final String CONDITION = "condition";
        public static final String PRIORITY = "priority";
    }
    public static final class Xposed {
        public static final String REPLACE_HOOKED_METHOD = "replace_hooked_method";
        public static final String BEFORE_HOOKED_METHOD = "before_hooked_method";
        public static final String AFTER_HOOKED_METHOD = "after_hooked_method";
        public static final String HOOK_FILTERS = "__hook_filters__";
    }
}
