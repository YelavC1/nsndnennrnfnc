package com.exteragram.messenger.plugins.models;
import com.chaquo.python.PyObject;
import com.exteragram.messenger.plugins.PluginsConstants;
public final class EditTextSetting extends SettingItem {
    public String key,hint,defaultValue,mask;
    public boolean multiline;
    public int maxLength;
    public PyObject onChangeCallback;
    public EditTextSetting(String key,String hint,String defaultValue,boolean multiline,int maxLength,
            String mask,PyObject onChangeCallback) {
        super(PluginsConstants.Settings.TYPE_EDIT_TEXT);
        this.key=key; this.hint=hint; this.defaultValue=defaultValue; this.multiline=multiline;
        this.maxLength=maxLength; this.mask=mask; this.onChangeCallback=onChangeCallback;
    }
    @Override public void cleanup(){super.cleanup();closeCallback(onChangeCallback);onChangeCallback=null;}
}
