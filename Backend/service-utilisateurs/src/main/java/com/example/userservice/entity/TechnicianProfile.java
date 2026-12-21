package com.example.userservice.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity @Table(name="technician_profile")
public class TechnicianProfile {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(length=120) private String speciality;
 @Column(length=160) private String serviceZone;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private Availability availability=Availability.AVAILABLE;
 /** Nombre d'interventions terminées (incrémenté à la réception de intervention.completed). */
 @Column(nullable=false) private Integer completedInterventions=0;
 /** Période d'indisponibilité déclarée (congé). */
 private LocalDate unavailableFrom;
 private LocalDate unavailableUntil;
 @OneToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="user_id",nullable=false,unique=true) private User user;
 protected TechnicianProfile(){}
 public TechnicianProfile(String speciality,String serviceZone){this.speciality=speciality;this.serviceZone=serviceZone;}
 public Long getId(){return id;} public String getSpeciality(){return speciality;} public String getServiceZone(){return serviceZone;} public Availability getAvailability(){return availability;}
 public Integer getCompletedInterventions(){return completedInterventions==null?0:completedInterventions;}
 public LocalDate getUnavailableFrom(){return unavailableFrom;} public LocalDate getUnavailableUntil(){return unavailableUntil;}
 public User getUser(){return user;}
 public void setUser(User user){this.user=user;} public void update(String s,String z){speciality=s;serviceZone=z;} public void setAvailability(Availability a){availability=a;}
 public void incrementCompleted(){completedInterventions=getCompletedInterventions()+1;}
 public void declareLeave(LocalDate from,LocalDate until){unavailableFrom=from;unavailableUntil=until;}
 public void clearLeave(){unavailableFrom=null;unavailableUntil=null;}
 /** Vrai si le technicien est en congé à la date donnée. */
 public boolean onLeave(LocalDate day){return unavailableFrom!=null&&!day.isBefore(unavailableFrom)&&(unavailableUntil==null||!day.isAfter(unavailableUntil));}
}
