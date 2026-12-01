package com.leap.library.model;

import com.leap.library.exception.ConflictException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookTest {

    @Test
    void newBookHasEveryCopyOnTheShelf() {
        Book book = new Book("Title", "Author", "isbn", 2);
        assertThat(book.getAvailableCopies()).isEqualTo(2);
    }

    @Test
    void cannotCheckOutMoreCopiesThanExist() {
        Book book = new Book("Title", "Author", "isbn", 1);
        book.checkOut();

        assertThatThrownBy(book::checkOut)
                .isInstanceOf(ConflictException.class)
                .hasMessage("No copies of 'Title' are available");
        assertThat(book.getAvailableCopies()).isZero();
    }

    @Test
    void cannotCheckInMoreCopiesThanExist() {
        Book book = new Book("Title", "Author", "isbn", 1);
        assertThatThrownBy(book::checkIn).isInstanceOf(IllegalStateException.class);
    }
}
