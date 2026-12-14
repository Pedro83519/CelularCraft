package org.slf4j; public class LoggerFactory { public static Logger getLogger(String n){ return new Logger(){
 public void info(String s,Object... a){System.out.println("[info] "+s);} public void warn(String s,Object... a){System.out.println("[warn] "+s+" "+java.util.Arrays.toString(a));}
 public void error(String s,Object... a){System.out.println("[error] "+s);} public void error(String s,Throwable t){System.out.println("[error] "+s+" "+t);} public void warn(String s,Throwable t){System.out.println("[warn] "+s+" "+t);} }; } }
