ALTER TABLE account ADD gate_mid INT, ADD FOREIGN KEY(gate_mid) REFERENCES meeting(id);
