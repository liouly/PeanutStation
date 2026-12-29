package dev.peanuts.app;
public final class TrailNavTest {
 static int n;static void check(boolean b){if(!b)throw new AssertionError(n);n++;}
 public static void main(String[] args){
 TrailNav nav=new TrailNav();int slab=16384;
 check(nav.at(-1,-1111,237,1892,0)==null);
 check(nav.at(0,Double.NaN,234,1892,0)==null);
 check(nav.at(0,0,90,0,0)==null);
 check(nav.at(0,-1130,237,1914,0).title.contains("希卡石板"));
 check(nav.at(slab,-1111.18,237.4,1892.15,68.2).title.contains("20 米"));
 check(nav.at(slab,-1104.71,237,1886.29,63.6).text.contains("向前"));
 for(int i=1;i<=5;i++)nav.at(slab,-1104.71-i*1.5,237,1886.29,-110);
 TrailNav.Step s=nav.at(slab,-1113.49,237,1888.62,-106.9);check(s.text.contains("走远"));
 check(s.line().contains("门旁石台") && s.line().contains("走远"));
 check(nav.at(slab,-1098,237,1879,70).line().contains("调查"));
 check(nav.at(slab,-1098,237,1879,70).line().contains("按 A"));
 check(nav.at(1,-804,190,1791,0).title.contains("初始之塔"));
 check(nav.at(2,-560,246,1694,0).text.contains("小平台"));
 check(nav.at(4,-650,180,1518,0).title.contains("磁力"));
 check(nav.at(24,-650,180,1518,0)==null);
 check(nav.at(1,-804,190,1791,Double.NaN).text.contains("小地图"));
 System.out.println("navigation OK "+n);
 }}