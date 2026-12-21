package com.example.userservice.service;
import com.example.userservice.dto.Requests;
import com.example.userservice.entity.*;
import com.example.userservice.exception.ApiException;
import com.example.userservice.messaging.UserEvents;
import com.example.userservice.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
@Service @Transactional
public class TechnicianService{
 private final UserRepository users;private final ApplicationEventPublisher events;
 public TechnicianService(UserRepository users,ApplicationEventPublisher events){this.users=users;this.events=events;}
 private User technician(Long id){User u=users.findById(id).orElseThrow(()->ApiException.notFound("Utilisateur"));if(u.getRole().getName()!=RoleName.TECHNICIAN||u.getTechnicianProfile()==null)throw new ApiException(HttpStatus.BAD_REQUEST,"L'utilisateur n'a pas le rôle TECHNICIAN");return u;}
 public TechnicianProfile get(Long id){return technician(id).getTechnicianProfile();}
 public TechnicianProfile update(Long id,Requests.TechnicianPayload p){TechnicianProfile t=technician(id).getTechnicianProfile();t.update(p.speciality(),p.serviceZone());return t;}
 /** Passage à UNAVAILABLE -> A2 (LEAVE, à partir d'aujourd'hui). Retour à AVAILABLE -> le congé est levé. */
 public TechnicianProfile availability(Long id,Requests.AvailabilityPayload p){
  User u=technician(id);TechnicianProfile t=u.getTechnicianProfile();Availability before=t.getAvailability();
  if(p.availability()!=Availability.UNAVAILABLE&&u.getStatus()!=UserStatus.ACTIVE)throw ApiException.conflict("Compte non actif : impossible de le rendre disponible");
  t.setAvailability(p.availability());
  if(p.availability()==Availability.UNAVAILABLE&&before!=Availability.UNAVAILABLE){t.declareLeave(LocalDate.now(),null);events.publishEvent(UserEvents.TechnicianUnavailable.of(id,UserEvents.Reason.LEAVE,LocalDate.now(),null));}
  if(p.availability()==Availability.AVAILABLE)t.clearLeave();
  return t;}
 /** Déclaration d'un congé planifié -> A2 : Maintenance réaffecte les interventions prévues sur la période. */
 public TechnicianProfile declareLeave(Long id,Requests.LeavePayload p){
  User u=technician(id);
  if(u.getStatus()!=UserStatus.ACTIVE)throw ApiException.conflict("Compte non actif");
  if(p.from().isBefore(LocalDate.now()))throw new ApiException(HttpStatus.BAD_REQUEST,"La date de début ne peut pas être dans le passé");
  if(p.until()!=null&&p.until().isBefore(p.from()))throw new ApiException(HttpStatus.BAD_REQUEST,"La date de fin doit être après la date de début");
  TechnicianProfile t=u.getTechnicianProfile();t.declareLeave(p.from(),p.until());
  if(!p.from().isAfter(LocalDate.now()))t.setAvailability(Availability.UNAVAILABLE);
  events.publishEvent(UserEvents.TechnicianUnavailable.of(id,UserEvents.Reason.LEAVE,p.from(),p.until()));
  return t;}
}
