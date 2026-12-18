package com.exteragram.messenger.plugins.ui;
import android.app.Activity;
import android.view.View;
import java.util.ArrayList;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
public class PluginsInfoActivity extends Activity {
    public void fillItems(ArrayList<?> items,UniversalAdapter adapter){}
    public void onClick(UItem item,View view,int position,float x,float y){}
    public static final class PreferenceItem {
        public static ArrayList<Object> getEntries(){return new ArrayList<>();}
    }
}
