package net.minecraft.network.chat.contents; public class TranslatableContents implements net.minecraft.network.chat.ComponentContents {
 final String key; final Object[] args; public TranslatableContents(String k,Object... a){key=k;args=a;} public String getKey(){return key;} public Object[] getArgs(){return args;} }
