package com.aquasentinel.serviceconsommation.exception;

// 422 : la requete est bien formee mais incoherente avec les regles metier
public class UnprocessableException extends RuntimeException {
    public UnprocessableException(String message) { super(message); }
}
