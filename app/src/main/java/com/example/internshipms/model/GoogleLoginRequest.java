package com.example.internshipms.model;

import com.google.gson.annotations.SerializedName;

public class GoogleLoginRequest {
    @SerializedName("id_token")
    public String idToken;
    public String role;
    public String name;
    @SerializedName("company_name")
    public String companyName;
    @SerializedName("contact_person")
    public String contactPerson;
    @SerializedName("device_name")
    public String deviceName;

    public GoogleLoginRequest(String idToken, String role, String name,
                              String companyName, String contactPerson, String deviceName) {
        this.idToken = idToken;
        this.role = role;
        this.name = name;
        this.companyName = companyName;
        this.contactPerson = contactPerson;
        this.deviceName = deviceName;
    }
}
