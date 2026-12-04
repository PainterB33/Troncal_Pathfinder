package com.troncalpathfinder.importer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class CsvReader {
    private CsvReader() {
    }

    static List<List<String>> parse(String csv) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean quoteClosed = false;

        for (int i = 0; i < csv.length(); i++) {
            char current = csv.charAt(i);
            if (i == 0 && current == '\uFEFF') {
                continue;
            }

            if (quoted) {
                if (current == '"') {
                    if (i + 1 < csv.length() && csv.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                        quoteClosed = true;
                    }
                } else {
                    field.append(current);
                }
                continue;
            }

            if (quoteClosed && current != ',' && current != '\r' && current != '\n') {
                throw new IOException("Unexpected character after a quoted CSV field at offset " + i);
            }

            if (current == '"') {
                if (field.length() != 0 || quoteClosed) {
                    throw new IOException("Unexpected quote in CSV field at offset " + i);
                }
                quoted = true;
            } else if (current == ',') {
                row.add(field.toString());
                field.setLength(0);
                quoteClosed = false;
            } else if (current == '\r' || current == '\n') {
                row.add(field.toString());
                if (row.size() > 1 || !row.getFirst().isEmpty()) {
                    rows.add(List.copyOf(row));
                }
                row.clear();
                field.setLength(0);
                quoteClosed = false;
                if (current == '\r' && i + 1 < csv.length() && csv.charAt(i + 1) == '\n') {
                    i++;
                }
            } else {
                field.append(current);
            }
        }

        if (quoted) {
            throw new IOException("Unterminated quoted CSV field");
        }
        if (!row.isEmpty() || field.length() > 0 || quoteClosed) {
            row.add(field.toString());
            if (row.size() > 1 || !row.getFirst().isEmpty()) {
                rows.add(List.copyOf(row));
            }
        }
        return List.copyOf(rows);
    }
}
