package com.educa.backend.course;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.course.dto.ChapterDto;
import com.educa.backend.course.dto.ChapterRequest;

@Service
public class ChapterService {

    private final ChapterRepository chapterRepository;
    private final CourseService courseService;
    private final CourseMapper mapper;

    public ChapterService(ChapterRepository chapterRepository, CourseService courseService, CourseMapper mapper) {
        this.chapterRepository = chapterRepository;
        this.courseService = courseService;
        this.mapper = mapper;
    }

    @Transactional
    public ChapterDto create(Long courseId, ChapterRequest request) {
        Course course = courseService.requireOwned(courseId);
        if (chapterRepository.existsByCourseIdAndPosition(courseId, request.position())) {
            throw new ApiException(HttpStatus.CONFLICT, "Un chapitre occupe déjà la position " + request.position());
        }
        Chapter chapter = new Chapter();
        chapter.setTitle(request.title().trim());
        chapter.setPosition(request.position());
        course.addChapter(chapter);
        return mapper.toChapterDto(chapterRepository.save(chapter));
    }

    @Transactional
    public ChapterDto update(Long chapterId, ChapterRequest request) {
        Chapter chapter = requireOwned(chapterId);
        if (request.position() != chapter.getPosition()
                && chapterRepository.existsByCourseIdAndPosition(chapter.getCourse().getId(), request.position())) {
            throw new ApiException(HttpStatus.CONFLICT, "Un chapitre occupe déjà la position " + request.position());
        }
        chapter.setTitle(request.title().trim());
        chapter.setPosition(request.position());
        return mapper.toChapterDto(chapter);
    }

    /** Réordonne tous les chapitres d'un cours ; les positions redeviennent 1, 2, 3… */
    @Transactional
    public List<ChapterDto> reorder(Long courseId, List<Long> ids) {
        courseService.requireOwned(courseId);
        List<Chapter> chapters = chapterRepository.findByCourseIdOrderByPosition(courseId);
        Map<Long, Chapter> byId = new LinkedHashMap<>();
        chapters.forEach(item -> byId.put(item.getId(), item));
        if (ids.size() != byId.size() || !byId.keySet().equals(Set.copyOf(ids))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La liste doit contenir tous les chapitres du cours, une seule fois");
        }
        // Positions uniques en base : passage par des valeurs négatives avant les positions définitives
        for (int i = 0; i < ids.size(); i++) {
            byId.get(ids.get(i)).setPosition(-(i + 1));
        }
        chapterRepository.flush();
        for (int i = 0; i < ids.size(); i++) {
            byId.get(ids.get(i)).setPosition(i + 1);
        }
        return ids.stream().map(byId::get).map(mapper::toChapterDto).toList();
    }

    @Transactional
    public void delete(Long chapterId) {
        chapterRepository.delete(requireOwned(chapterId));
    }

    @Transactional(readOnly = true)
    public Chapter requireOwned(Long chapterId) {
        Chapter chapter = chapterRepository.findById(chapterId)
                .orElseThrow(() -> new ResourceNotFoundException("Chapitre introuvable"));
        courseService.requireOwned(chapter.getCourse().getId());
        return chapter;
    }
}
