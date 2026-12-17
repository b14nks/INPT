package dev.quietkeys.input;
import java.io.*;
import java.util.*;
public class EngineTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Engine engine=new Engine(new FileInputStream("assets/english.txt"));
        System.out.println(engine.ranks.size()+" English entries");
        check(engine.ranks.size()>60000,"Missing dictionary");
        for(String pair:"teh:the adn:and helo:hello yuo:you peopel:people messgae:message keyboard:keyboard quiet:quiet".split(" ")){
            String[] p=pair.split(":");String found=engine.correct(p[0]);check(found.equals(p[1]),pair+" got "+found);
        }
        check(engine.choices("teh").get(1).equals("the"),"Correction placement");
        check(engine.choices("keybo").contains("keyboard"),"Completion");
        Random random=new Random(23);
        for(String word:"home hello world keyboard swipe park coffee morning tomorrow thanks there time friend today meeting".split(" ")){
            float[] path=Engine.path(word);
            for(int i=0;i<path.length;i++)path[i]+=.28f*(random.nextFloat()-.5f);
            List<String> hits=engine.swipe(path);
            System.out.println(word+" -> "+hits);
            check(!hits.isEmpty()&&hits.get(0).equals(word),word);
        }
    }
}
