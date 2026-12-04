package sn.alumnileg.vote.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import sn.alumnileg.vote.domain.Contest;

public interface ContestRepository extends JpaRepository<Contest, Long> {

    @EntityGraph(attributePaths = "candidates")
    List<Contest> findAllByOrderByDisplayOrderAsc();
}
