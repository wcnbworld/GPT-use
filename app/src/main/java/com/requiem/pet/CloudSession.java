package com.requiem.pet;
import java.util.List;
/** Login identity and Drive grant are separate, account-bound, and memory-only for tokens. */
final class CloudSession {
    private String account,token="";private final java.util.Set<String> granted=new java.util.HashSet<>();private int epoch;
    CloudSession(String cachedAccount){account=cachedAccount==null?"":cachedAccount;}
    String account(){return account;}String token(){return token;}boolean signedIn(){return !account.isEmpty();}boolean authorized(){return authorized(DriveApi.SCOPE);}
    boolean authorized(String required){return !token.isEmpty()&&granted.contains(required);}
    int begin(){return ++epoch;}int epoch(){return epoch;}
    void login(String email){epoch++;account=email;token="";granted.clear();}
    void logout(){epoch++;account="";token="";granted.clear();}
    void clearGrant(){epoch++;token="";granted.clear();}
    boolean grant(int expectedEpoch,String expectedAccount,String candidate,List<String> scopes){
        return grant(expectedEpoch,expectedAccount,candidate,scopes,DriveApi.SCOPE);
    }
    boolean grant(int expectedEpoch,String expectedAccount,String candidate,List<String> scopes,String required){
        if(!DriveApi.SCOPE.equals(required)&&!NoteFolder.SCOPE.equals(required)&&!DriveMarkdown.READ_SCOPE.equals(required))return false;
        if(expectedEpoch!=epoch||!account.equals(expectedAccount)||account.isEmpty()||candidate==null||candidate.isEmpty()||scopes==null||!scopes.contains(required))return false;
        token=candidate;granted.clear();for(String value:scopes)if(DriveApi.SCOPE.equals(value)||NoteFolder.SCOPE.equals(value)||DriveMarkdown.READ_SCOPE.equals(value))granted.add(value);return true;
    }
}
