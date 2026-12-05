package com.hans.android.calendarreminder;

import android.os.Build;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

/** Owner-approved enrollment. A public request ID is not an access credential. */
final class EnrollmentClient {
    static final String ROUTE="/explorer/calendar/pair";
    private EnrollmentClient() {}
    static final class Expired extends IOException { Expired(){super("Approval request expired");} }
    static final class Session {
        final String server,id,proof;
        final long expires;
        final int minutes;
        Session(String server,String id,String proof,long expires,int minutes) {
            this.server=CalendarStore.validatedServer(server);
            if(!id.matches("[a-f0-9]{32}") || !proof.matches("[a-f0-9]{64}") ||
                    expires<=0 || minutes<0 || minutes>1440) throw new IllegalArgumentException("Invalid enrollment");
            this.id=id;this.proof=proof;this.expires=expires;this.minutes=minutes;
        }
        String approvalUrl(){return server+ROUTE+"/approve?id="+id;}
        String serialize() throws Exception {
            return new JSONObject().put("server",server).put("id",id).put("proof",proof)
                .put("expires",expires).put("minutes",minutes).toString();
        }
        static Session parse(String value) throws Exception {
            JSONObject data=new JSONObject(value);
            return new Session(data.getString("server"),data.getString("id"),data.getString("proof"),
                data.getLong("expires"),data.getInt("minutes"));
        }
    }
    static String hex(byte[] value) {
        final char[] alphabet="0123456789abcdef".toCharArray();
        char[] out=new char[value.length*2];
        for(int i=0;i<value.length;i++){int n=value[i]&255;out[2*i]=alphabet[n>>>4];out[2*i+1]=alphabet[n&15];}
        return new String(out);
    }
    private static JSONObject post(String server,String route,JSONObject data,int connect,int read) throws Exception {
        URL url=new URL(CalendarStore.validatedServer(server)+ROUTE+route);
        HttpURLConnection connection=(HttpURLConnection)url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(connect);
        connection.setReadTimeout(read);
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
        connection.setRequestProperty("Accept","application/json");
        connection.setRequestProperty("Cache-Control","no-store");
        byte[] content=data.toString().getBytes(StandardCharsets.UTF_8);
        try {
            try(OutputStream out=connection.getOutputStream()){out.write(content);}
            int status=connection.getResponseCode();
            if(status==410) throw new Expired();
            if(status!=200) throw new IOException("Raspi enrollment HTTP "+status);
            byte[] result;
            try(InputStream in=connection.getInputStream()){result=CalendarStore.readAll(in,4096);}
            JSONObject response=new JSONObject(new String(result,StandardCharsets.UTF_8));
            if(!response.optBoolean("ok")) throw new IOException("Enrollment not accepted");
            return response;
        } finally {Arrays.fill(content,(byte)0);connection.disconnect();}
    }
    static Session begin(String server,int minutes) throws Exception {
        byte[] secret=new byte[32];new SecureRandom().nextBytes(secret);
        String proof=hex(secret),digest=hex(MessageDigest.getInstance("SHA-256").digest(secret));
        Arrays.fill(secret,(byte)0);
        String label=(Build.MANUFACTURER+" "+Build.MODEL).trim().replaceAll("[\\p{Cntrl}]","");
        if(label.isEmpty()) label="Android";
        if(label.length()>100) label=label.substring(0,100);
        JSONObject response=post(server,"/start",new JSONObject().put("proof_hash",digest).put("label",label),7000,7000);
        int ttl=response.optInt("expires_seconds",0);
        if(ttl<30 || ttl>1200) throw new IOException("Unexpected enrollment lifetime");
        return new Session(server,response.getString("pair_id"),proof,System.currentTimeMillis()+ttl*1000L,minutes);
    }
    static String poll(Session session,int connect,int read) throws Exception {
        if(System.currentTimeMillis()>=session.expires) throw new Expired();
        JSONObject response=post(session.server,"/poll",
            new JSONObject().put("pair_id",session.id).put("secret",session.proof),connect,read);
        if("pending".equals(response.optString("status"))) return null;
        if(!"paired".equals(response.optString("status"))) throw new IOException("Invalid enrollment response");
        String token=response.optString("token","");
        if(!token.matches("[A-Za-z0-9_-]{32,256}")) throw new IOException("Invalid device credential");
        return token;
    }
}
