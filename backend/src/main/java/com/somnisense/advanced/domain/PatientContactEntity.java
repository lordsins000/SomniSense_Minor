package com.somnisense.advanced.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "patient_contacts")
public class PatientContactEntity {

    @Id
    @Column(name = "patient_id", nullable = false, updatable = false)
    private UUID patientId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "primary_phone", length = 40)
    private String primaryPhone;

    @Column(name = "secondary_phone", length = 40)
    private String secondaryPhone;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "address_line", length = 255)
    private String addressLine;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "state_region", length = 100)
    private String stateRegion;

    @Column(name = "postal_code", length = 32)
    private String postalCode;

    @Column(name = "country", length = 100)
    private String country;

    @Column(name = "emergency_contact_name", length = 160)
    private String emergencyContactName;

    @Column(name = "emergency_contact_relationship", length = 80)
    private String emergencyContactRelationship;

    @Column(name = "emergency_contact_phone", length = 40)
    private String emergencyContactPhone;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by_subject", nullable = false, updatable = false)
    private String createdBySubject;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by_subject", nullable = false)
    private String updatedBySubject;

    protected PatientContactEntity() {
    }

    public PatientContactEntity(UUID patientId, UUID tenantId, String actorSubject) {
        Instant now = Instant.now();
        this.patientId = patientId;
        this.tenantId = tenantId;
        this.createdAt = now;
        this.createdBySubject = actorSubject;
        this.updatedAt = now;
        this.updatedBySubject = actorSubject;
    }

    public UUID getPatientId() { return patientId; }
    public UUID getTenantId() { return tenantId; }
    public String getPrimaryPhone() { return primaryPhone; }
    public String getSecondaryPhone() { return secondaryPhone; }
    public String getEmail() { return email; }
    public String getAddressLine() { return addressLine; }
    public String getCity() { return city; }
    public String getStateRegion() { return stateRegion; }
    public String getPostalCode() { return postalCode; }
    public String getCountry() { return country; }
    public String getEmergencyContactName() { return emergencyContactName; }
    public String getEmergencyContactRelationship() { return emergencyContactRelationship; }
    public String getEmergencyContactPhone() { return emergencyContactPhone; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBySubject() { return createdBySubject; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBySubject() { return updatedBySubject; }

    public void updateContact(
            String primaryPhone,
            String secondaryPhone,
            String email,
            String addressLine,
            String city,
            String stateRegion,
            String postalCode,
            String country,
            String emergencyContactName,
            String emergencyContactRelationship,
            String emergencyContactPhone,
            String actorSubject
    ) {
        this.primaryPhone = blankToNull(primaryPhone);
        this.secondaryPhone = blankToNull(secondaryPhone);
        this.email = blankToNull(email);
        this.addressLine = blankToNull(addressLine);
        this.city = blankToNull(city);
        this.stateRegion = blankToNull(stateRegion);
        this.postalCode = blankToNull(postalCode);
        this.country = blankToNull(country);
        this.emergencyContactName = blankToNull(emergencyContactName);
        this.emergencyContactRelationship = blankToNull(emergencyContactRelationship);
        this.emergencyContactPhone = blankToNull(emergencyContactPhone);
        this.updatedAt = Instant.now();
        this.updatedBySubject = actorSubject;
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
