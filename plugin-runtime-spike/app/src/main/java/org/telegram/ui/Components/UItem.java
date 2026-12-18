package org.telegram.ui.Components;
import android.view.View;
import com.exteragram.messenger.plugins.models.SettingItem;
public class UItem {
    public int id;
    public SettingItem settingItem;
    public static UItem asCustom(View view){return new UItem();}
    public abstract static class UItemFactory<V extends View> {
        public boolean isShadow(){return false;}
        public boolean isClickable(){return true;}
    }
}
