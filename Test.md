# API curl tests

Start the application with `mvn spring-boot:run`, then use `http://localhost:8080`.

## Get a JWT

```sh
curl -i -X POST http://localhost:8081/api/auth/token \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"changeit"}'
```

Save the token for subsequent calls:

```sh
TOKEN=$(curl -s -X POST http://localhost:8081/api/auth/token \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"changeit"}' \
  | sed -E 's/.*"token":"([^"]+)".*/\1/')
```

## Blocked without authentication

```sh
curl -i http://localhost:8081/api/requests
```

Expected: `401 Unauthorized`.

## Create a customer (CustomerDto)

```sh
curl -i -X POST http://localhost:8081/api/requests \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"firstName":"Alice","lastName":"Smith","email":"alice@example.com"}'
```

```sh
curl -i -X POST http://localhost:8081/api/requests \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"firstName":"Becky","lastName":"Rodriguez","email":"becky@example.com"}'
```

## Get all customers

```sh
curl -i http://localhost:8081/api/requests \
  -H "Authorization: Bearer $TOKEN"
```

## Replace a customer (CustomerDto)

The path `customerId` must exist (404 if unknown). All fields are replaced; any ID in the body is ignored.

```sh
curl -i -X PUT http://localhost:8081/api/requests/1 \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"firstName":"Alice","lastName":"Jones","email":"alice.jones@example.com"}'
```

## Patch a customer (CustomerDto)

The path `customerId` must exist (404 if unknown); only the fields provided are updated, and any ID in the body is ignored.

```sh
curl -i -X PATCH http://localhost:8081/api/requests/1 \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"email":"alice.new@example.com"}'
```

## Delete a customer

```sh
curl -i -X DELETE http://localhost:8081/api/requests/1 \
  -H "Authorization: Bearer $TOKEN"
```

## Invalid login

```sh
curl -i -X POST http://localhost:8081/api/auth/token \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"wrong"}'
```

Expected: `401 Unauthorized`.
