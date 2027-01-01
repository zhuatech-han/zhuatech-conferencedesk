CREATE TABLE account(
 id INT PRIMARY KEY AUTO_INCREMENT,login VARCHAR(32) UNIQUE NOT NULL,label VARCHAR(40) NOT NULL,
 passhash CHAR(60) NOT NULL, kind ENUM('admin','gate','partner','customer') NOT NULL,
 enabled INT NOT NULL DEFAULT 1,revision INT NOT NULL DEFAULT 1,created DATETIME NOT NULL,
 balance BIGINT NOT NULL DEFAULT 0 CHECK(balance>=0)
);
CREATE TABLE audit(id INT PRIMARY KEY AUTO_INCREMENT,actor VARCHAR(40),action VARCHAR(24),target VARCHAR(80),result VARCHAR(16),created DATETIME);
CREATE TABLE meeting(
 id INT PRIMARY KEY AUTO_INCREMENT,name VARCHAR(60) UNIQUE NOT NULL,venue VARCHAR(80) NOT NULL,
 starts DATE,ends DATE,opens DATETIME,closes DATETIME,capacity INT,per_order INT,
 enabled INT,queue_on INT,refund_on INT,notice TEXT,cover MEDIUMBLOB,fields TEXT,display_mode VARCHAR(16),
 first_no INT,digits INT,revision INT DEFAULT 1
);
CREATE TABLE tier(id INT PRIMARY KEY AUTO_INCREMENT,mid INT NOT NULL,name VARCHAR(40),price INT,capacity INT,enabled INT,
 UNIQUE(mid,name),FOREIGN KEY(mid) REFERENCES meeting(id));
CREATE TABLE guest(id INT PRIMARY KEY AUTO_INCREMENT,name VARCHAR(40),job VARCHAR(80),bio TEXT);
CREATE TABLE agenda(id INT PRIMARY KEY AUTO_INCREMENT,mid INT,gid INT,name VARCHAR(80),hall VARCHAR(60),begins DATETIME,finishes DATETIME,
 FOREIGN KEY(mid) REFERENCES meeting(id), FOREIGN KEY(gid) REFERENCES guest(id),INDEX(mid,hall,begins));
CREATE TABLE channel(id INT PRIMARY KEY AUTO_INCREMENT,mid INT,partner INT,name VARCHAR(40),token CHAR(36) UNIQUE,rate INT,enabled INT,
 UNIQUE(mid,name),FOREIGN KEY(mid) REFERENCES meeting(id), FOREIGN KEY(partner) REFERENCES account(id));
CREATE TABLE booking(
 id INT PRIMARY KEY AUTO_INCREMENT,mid INT NOT NULL,tid INT NOT NULL,cid INT,owner_id INT NOT NULL,serial_no VARCHAR(16),qty INT,
 contacts TEXT,answers TEXT,amount BIGINT,commission BIGINT,group_name VARCHAR(32),state VARCHAR(12),due DATETIME,
 created DATETIME,paid DATETIME,checked DATETIME,settled DATETIME,code CHAR(36) UNIQUE,request_id CHAR(36) UNIQUE,
 UNIQUE(mid,serial_no),INDEX(mid,state,id),INDEX(owner_id,id),INDEX(cid,state),
 FOREIGN KEY(mid) REFERENCES meeting(id), FOREIGN KEY(tid) REFERENCES tier(id), FOREIGN KEY(cid) REFERENCES channel(id), FOREIGN KEY(owner_id) REFERENCES account(id)
);
CREATE TABLE ledger(id INT PRIMARY KEY AUTO_INCREMENT,uid INT,bid INT,action VARCHAR(24),amount BIGINT,reference_no VARCHAR(48) UNIQUE,created DATETIME,
 FOREIGN KEY(uid) REFERENCES account(id),FOREIGN KEY(bid) REFERENCES booking(id));
CREATE TABLE notice(id INT PRIMARY KEY AUTO_INCREMENT,recipient INT,mid INT,bid INT,body VARCHAR(500),created DATETIME,seen INT DEFAULT 0,
 INDEX(recipient,seen,id), FOREIGN KEY(recipient) REFERENCES account(id));
