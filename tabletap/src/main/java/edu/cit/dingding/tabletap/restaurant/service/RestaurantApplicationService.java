package edu.cit.dingding.tabletap.restaurant.service;

import edu.cit.dingding.tabletap.restaurant.model.*;
import edu.cit.dingding.tabletap.restaurant.repository.*;
import edu.cit.dingding.tabletap.user.model.*;
import edu.cit.dingding.tabletap.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import java.util.*;

@Service public class RestaurantApplicationService {
 private final RestaurantApplicationRepository applications; private final RestaurantRepository restaurants; private final UserRepository users;
 public RestaurantApplicationService(RestaurantApplicationRepository a, RestaurantRepository r, UserRepository u){applications=a;restaurants=r;users=u;}
 @Transactional public RestaurantApplication apply(User applicant,String name,String address,String description){
  if(applicant.getRole()!=Role.DINER) throw new ResponseStatusException(HttpStatus.CONFLICT,"Only diner accounts can apply");
  if(applications.existsByApplicantUserIdAndStatus(applicant.getUserId(),"PENDING")) throw new ResponseStatusException(HttpStatus.CONFLICT,"You already have a pending application");
  RestaurantApplication a=new RestaurantApplication(); a.setApplicant(applicant); a.setRestaurantName(name.trim()); a.setAddress(address.trim()); a.setDescription(description); return applications.save(a);
 }
 @Transactional(readOnly=true) public List<RestaurantApplication> pending(){return applications.findByStatusAndApplicantEmailVerifiedTrueOrderBySubmittedAtAsc("PENDING");}
 @Transactional(readOnly=true) public List<RestaurantApplication> mine(UUID id){return applications.findByApplicantUserIdOrderBySubmittedAtDesc(id);}
 @Transactional public RestaurantApplication review(UUID id,boolean approve,String note){
  RestaurantApplication a=applications.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Application not found"));
  if(!"PENDING".equals(a.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT,"Application has already been reviewed");
  a.setStatus(approve?"APPROVED":"REJECTED"); a.setReviewNote(note); a.setReviewedAt(LocalDateTime.now());
  if(approve){User owner=a.getApplicant(); owner.setRole(Role.OWNER); users.save(owner); Restaurant r=new Restaurant(); r.setOwner(owner); r.setName(a.getRestaurantName()); r.setAddress(a.getAddress()); r.setDescription(a.getDescription()); restaurants.save(r);}
  return applications.save(a);
 }
}
