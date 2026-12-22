package com.example.internshipms.model;

import com.google.gson.annotations.SerializedName;

public class LoginResponseData {
    @SerializedName("needs_registration")
    public boolean needsRegistration;
    @SerializedName("google_profile")
    public GoogleProfile googleProfile;
    public String token;
    @SerializedName("token_type")
    public String tokenType;
    public User user;
}

