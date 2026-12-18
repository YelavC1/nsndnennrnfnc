package com.exteragram.messenger.plugins.models;
import com.chaquo.python.PyObject;
import com.exteragram.messenger.plugins.PluginsConstants;
public final class TextSetting extends SettingItem {
    public String text,subtext;
    public boolean accent,red;
    public PyObject onClickCallback,createSubFragmentCallback;
    public TextSetting(String text,String subtext,String icon,boolean accent,boolean red,
            PyObject onClickCallback,PyObject createSubFragmentCallback,PyObject onLongClickCallback,
            String linkAlias) {
        super(PluginsConstants.Settings.TYPE_TEXT,icon,onLongClickCallback,linkAlias);
        this.text=text;this.subtext=subtext;this.accent=accent;this.red=red;
        this.onClickCallback=onClickCallback;this.createSubFragmentCallback=createSubFragmentCallback;
    }
    @Override public void cleanup(){
        super.cleanup();closeCallback(onClickCallback);closeCallback(createSubFragmentCallback);
        onClickCallback=null;createSubFragmentCallback=null;
    }
}
