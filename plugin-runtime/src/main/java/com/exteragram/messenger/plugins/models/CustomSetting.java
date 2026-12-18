package com.exteragram.messenger.plugins.models;
import android.view.View;
import com.chaquo.python.PyObject;
import com.exteragram.messenger.plugins.Plugin;
import com.exteragram.messenger.plugins.PluginsConstants;
import org.telegram.ui.Components.UItem;
public final class CustomSetting extends SettingItem {
    public PyObject onClickCallback,createSubFragmentCallback,factoryArgs;
    public UItem item;
    public Factory<?> factory;
    private CustomSetting(PyObject onClick,PyObject createSub,PyObject onLong,String link){
        super(PluginsConstants.Settings.TYPE_CUSTOM,null,onLong,link);
        this.onClickCallback=onClick;this.createSubFragmentCallback=createSub;
    }
    public CustomSetting(UItem item,PyObject onClick,PyObject createSub,PyObject onLong,String link){
        this(onClick,createSub,onLong,link);this.item=item;if(item!=null)item.settingItem=this;
    }
    public CustomSetting(Factory<?> factory,PyObject onClick,PyObject createSub,PyObject onLong,String link){
        this(onClick,createSub,onLong,link);this.factory=factory;
    }
    public CustomSetting(Factory<?> factory,PyObject factoryArgs,PyObject onClick,PyObject createSub,
            PyObject onLong,String link){
        this(factory,onClick,createSub,onLong,link);this.factoryArgs=factoryArgs;
    }
    public CustomSetting(View view,PyObject onClick,PyObject createSub,PyObject onLong,String link){
        this(UItem.asCustom(view),onClick,createSub,onLong,link);
    }
    @Override public void cleanup(){
        super.cleanup();closeCallback(onClickCallback);closeCallback(createSubFragmentCallback);
        closeCallback(factoryArgs);onClickCallback=null;createSubFragmentCallback=null;factoryArgs=null;
    }
    public abstract static class Factory<V extends View> extends UItem.UItemFactory<V> {
        public boolean isShadowValue=false,isClickableValue=true;
        public UItem create(Plugin plugin,CustomSetting setting,PyObject args){return null;}
        public void onClick(Plugin plugin,UItem item,View view){}
        public void onLongClick(Plugin plugin,UItem item,View view){}
        @Override public boolean isShadow(){return isShadowValue;}
        @Override public boolean isClickable(){return isClickableValue;}
    }
}
