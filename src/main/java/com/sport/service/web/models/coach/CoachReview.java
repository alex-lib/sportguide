package com.sport.service.web.models.coach;

import com.sport.service.entities.Coach;
import com.sport.service.entities.Place;

import java.util.List;

public record CoachReview(Long id, Long coachId, CoachApplication data, List<Location> workPlaces,
                          Profile original, boolean replacePhoto) {
    public record Status(Long coachId, boolean pending) {}
    public record Location(Long id, String name, String address) {}
    public record Profile(CoachApplication data, List<Location> workPlaces, String photoUrl, Long version) {
        public static Profile from(Coach coach) {
            var form = new CoachApplication(coach.getName(), "@" + coach.getSubscriber().getUsername(), coach.getSportTypes(),
                    coach.getAge(), coach.getSex(), coach.getYearsOfExperience(), coach.getEducation(), coach.getPhoneNumber(),
                    coach.getDescription(), coach.getWorkPlaces().stream().map(Place::getId).toList(), coach.getOtherWorkPlaces());
            return new Profile(form, locations(coach.getWorkPlaces()), coach.getPhotoUrl(), coach.getVersion());
        }
    }

    public static List<Location> locations(List<Place> places) {
        return places.stream().map(p -> new Location(p.getId(), p.getName(), p.getAddress())).toList();
    }
}
