package com.leap.library.model;

import com.leap.library.exception.ConflictException;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/**
 * RICH MODEL: a book protects its own stock.
 * {@code availableCopies} always stays between 0 and {@code totalCopies}.
 */
@Entity
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;
    private String author;
    private String isbn;
    private int totalCopies;
    private int availableCopies;

    /** For JPA only. */
    protected Book() {
    }

    /** A new book starts with every copy on the shelf. */
    public Book(String title, String author, String isbn, int totalCopies) {
        if (totalCopies < 1) {
            throw new IllegalArgumentException("A book needs at least one copy");
        }
        this.title = title;
        this.author = author;
        this.isbn = isbn;
        this.totalCopies = totalCopies;
        this.availableCopies = totalCopies;
    }

    /** Takes one copy off the shelf. */
    public void checkOut() {
        if (availableCopies <= 0) {
            throw new ConflictException("No copies of '" + title + "' are available");
        }
        availableCopies--;
    }

    /** Puts one copy back on the shelf. */
    public void checkIn() {
        if (availableCopies >= totalCopies) {
            // Should never happen. If it does, the data is corrupt, so fail loudly (500).
            throw new IllegalStateException("All copies of '" + title + "' are already on the shelf");
        }
        availableCopies++;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getAuthor() {
        return author;
    }

    public String getIsbn() {
        return isbn;
    }

    public int getTotalCopies() {
        return totalCopies;
    }

    public int getAvailableCopies() {
        return availableCopies;
    }
}
