package com.portfolio.fincore.auth;

record LoginResponse(String accessToken, long expiresIn, String role) {
    @Override
    public String toString() {
        return "LoginResponse[token=redacted, expiresIn=" + expiresIn + ", role=" + role + "]";
    }
}
