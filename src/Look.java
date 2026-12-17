package dev.quietkeys.input;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import static dev.quietkeys.input.Setup.*;

final class Look {
    final String name;
    final int bg,panel,fg,muted,accent,secondary,line,radius;
    final Typeface font;
    Look(String n,int b,int p,int f,int m,int a,int s,int l,int r){
        name=n;bg=b;panel=p;fg=f;muted=m;accent=a;secondary=s;line=l;radius=r;
        font=n.matches("EVA.*|Amber|Phosphor|Blueprint|Industrial|Gameboy|Nothing")?Typeface.MONOSPACE:
             n.matches("Sakura|Bonsai|Oxide|Paper")?Typeface.SERIF:Typeface.DEFAULT;
    }
    // Local copies of KRNL's built-in color and shape tokens.
    static final Look[] ALL={
        new Look("Frutiger Aero",0xffd9f7ff,0xffeffdff,0xff063458,0xff305873,0xff005b99,0xff29610e,0xff97c8db,18),
        new Look("Paper",0xfff6f5ed,0xffeeeee4,0xff20221e,0xff5b5e54,0xff595e53,0xff20221e,0xffb9bbb0,3),
        new Look("Nothing",0xff101010,0xff212121,0xfff6f6f6,0xffbcbcbc,0xffff493e,0xfff6f6f6,0xff494949,24),
        new Look("EVA-UI",0xff090c0d,0xff141919,0xffffefcf,0xffa2aaa1,0xffff702e,0xff78ffce,0xff283535,0),
        new Look("Frost",0xfff0faff,0xffdbeef7,0xff153245,0xff41647b,0xff125d88,0xff006570,0xffc2d0d8,12),
        new Look("Phosphor",0xff050a06,0xff0b2113,0xffb6ffca,0xff75cd94,0xff39ff70,0xff9effb8,0xff176b35,1),
        new Look("Amber",0xff140d06,0xff2b1a0c,0xffffe8bb,0xffd3a469,0xffffb337,0xffffd583,0xff453b2c,4),
        new Look("Blueprint",0xff082b59,0xff103969,0xfff0faff,0xffa3cae9,0xff82d9ff,0xfff0faff,0xff1769aa,0),
        new Look("Sakura",0xfffff4f4,0xfff8e3e8,0xff4d2038,0xff845168,0xff9b345a,0xff703556,0xffdac7cd,19),
        new Look("Midnight",0xff101022,0xff252544,0xffe8e6ff,0xffb5b0d6,0xffac9cff,0xffcec8ff,0xff3d3d50,16),
        new Look("Monochrome",0xff000000,0xff191919,0xffffffff,0xffbcbcbc,0xffffffff,0xffdcdcdc,0xff363636,6),
        new Look("Solaris",0xfffff1cf,0xfff5e2b3,0xff402717,0xff755039,0xffa93e0b,0xff805100,0xffd7c7a8,10),
        new Look("Industrial",0xff161616,0xff303030,0xffeeeeee,0xffbbbbbb,0xffffd400,0xffeeeeee,0xff434343,0),
        new Look("Ocean",0xff051c29,0xff0b3243,0xffdbfff7,0xff95c8cc,0xff48ddd8,0xff9af4cb,0xff324c54,20),
        new Look("Bonsai",0xffecf0dd,0xffdfe8d2,0xff1a392d,0xff49614e,0xff336147,0xff284d40,0xffc0cab8,9),
        new Look("Vapor",0xff190c32,0xff30194e,0xfffff1ff,0xffd7b3ee,0xffff61ca,0xff57f4ff,0xff493c5d,7),
        new Look("Oxide",0xff241913,0xff3b2921,0xfff4dec0,0xffd3b292,0xffef905d,0xffe5c498,0xff504237,2),
        new Look("EVA-UI Modern",0xff09090b,0xff18181b,0xfffafafa,0xff9f9fa9,0xffd5b465,0xff8f9bdc,0xff27272a,0),
        new Look("EVA-UI Mono",0xff0a0a0a,0xff171717,0xffffffff,0xffa1a1a1,0xffe9e9e9,0xffb4b4b4,0xff262626,0),
        new Look("Gameboy",0xff9bbc0f,0xff8bac0f,0xff0f380f,0xff306230,0xff0f380f,0xff306230,0xff8bac0f,0)
    };
    static Look current(Context c){
        String n=prefs(c).getString("theme","Auto");
        if(n.equals("Auto"))n=(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES?"Monochrome":"Paper";
        for(Look look:ALL)if(look.name.equals(n))return look;
        return ALL[1];
    }
    static LinearLayout picker(Context c,Runnable update){
        String selected=prefs(c).getString("theme","Auto");
        Look look=current(c);
        LinearLayout holder=new LinearLayout(c);holder.setOrientation(LinearLayout.VERTICAL);
        TextView button=label(c,"",15);
        String title="Theme   /   "+(selected.equals("Auto")?"Auto · "+look.name:selected);
        button.setText(title+"   ▾");button.setTextColor(look.accent);button.setGravity(Gravity.CENTER);
        button.setBackground(rounded(look.panel,dp(c,look.radius)));
        holder.addView(button,-1,dp(c,48));
        LinearLayout grid=new LinearLayout(c);grid.setOrientation(LinearLayout.VERTICAL);
        grid.setVisibility(View.GONE);holder.addView(grid);
        button.setOnClickListener(v->{
            boolean open=grid.getVisibility()!=View.VISIBLE;
            grid.setVisibility(open?View.VISIBLE:View.GONE);
            button.setText(title+(open?"   ▴":"   ▾"));
        });
        LinearLayout row=null;
        for(int i=-1;i<ALL.length;i++){
            if(i<0||i%2==0){row=new LinearLayout(c);grid.addView(row,-1,dp(c,54));}
            Look option=i<0?look:ALL[i];String key=i<0?"Auto":option.name;
            TextView t=label(c,(selected.equals(key)?"✓ ":"")+(i<0?"Auto · follow system":key),14);
            t.setTextColor(option.accent);t.setTypeface(option.font,Typeface.BOLD);t.setGravity(Gravity.CENTER);
            t.setBackground(rounded(option.bg,dp(c,option.radius)));
            t.setOnClickListener(v->{
                prefs(c).edit().putString("theme",key).apply();update.run();
            });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
            lp.setMargins(dp(c,2),dp(c,3),dp(c,2),dp(c,2));row.addView(t,lp);
        }
        return holder;
    }
}
