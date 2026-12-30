package com.competitorpulse.store;

import com.competitorpulse.model.Competitor;
import com.competitorpulse.model.Post;
import com.competitorpulse.model.User;
import java.util.ArrayList;
import java.util.List;

/** The EclipseStore root. New fields are null in data stored before them. */
public final class DataRoot {

    final List<User> users = new ArrayList<>();
    final List<Competitor> competitors = new ArrayList<>();
    final List<Post> posts = new ArrayList<>();
}
