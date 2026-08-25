CREATE SEQUENCE themes_id_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE themes (
    id              INTEGER PRIMARY KEY DEFAULT nextval('themes_id_seq'),
    primary_color   VARCHAR(7) NOT NULL,
    secondary_color VARCHAR(7) NOT NULL,
    on_primary      VARCHAR(7) NOT NULL,
    on_secondary    VARCHAR(7) NOT NULL,
    error_color     VARCHAR(7) NOT NULL,
    no_error        VARCHAR(7) NOT NULL
);

INSERT INTO themes (primary_color, secondary_color, on_primary, on_secondary, error_color, no_error) VALUES
  ('#5B9BD5', '#A4C8E8', '#FFFFFF', '#1A1A1A', '#D64545', '#2E7D32'),
  ('#E8927C', '#F5C4B8', '#1A1A1A', '#1A1A1A', '#B71C1C', '#1A1A1A'),
  ('#9B8EC4', '#C9BFE0', '#FFFFFF', '#2D2640', '#C62828', '#2D2640'),
  ('#607D8B', '#90A4AE', '#FFFFFF', '#263238', '#EF5350', '#263238');
