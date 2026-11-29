# System Design

Learning HLD and LLD 

Resources
- https://github.com/paraggoyal28/system-design-primer
- https://github.com/paraggoyal28/system_design
- https://github.com/paraggoyal28/Computer-Science-Papers-For-System-Design
- https://github.com/paraggoyal28/awesome-system-design-resources
- https://github.com/paraggoyal28/system-design-resources
- https://github.com/paraggoyal28/grokking-the-object-oriented-design-interview
- https://github.com/paraggoyal28/Data-Structure-Algorithms-LLD-HLD

# Message Queue
1. Distributes asynchronous requests
2. Producers/Publishers create messages and publish them to a message queue
3. Consumers/Subscribers connect to the queue, and perform actions defined by messages
4. Producers and consumers can be scaled independently i.e. consumers can read when publishers are unavailable, and publishers can push when
consumers are unavailable
5. When size of queue becomes large, more workers are added to reduce processing time.
6. However, if queue is empty most of the time, number of workers can be reduced.

# Monitoring
1. Identify errors and problems in the system
2. Monitor error per server level or use tools to aggregate them to centralized service for easy search and viewing
3. Metrics help us gain business insights and understand the health status of the system.
Useful metrics are:
a. Host level metrics: CPU, Memory, disk I/O
b. Aggregated level metrics: Performance of entire database tier, cache tier, etc.
c. Key business metrics: daily active users, retention, revenue, etc.
d. Automation: Build or leverage automaton tools to improve productivity. Continuous Integration is a good practice.
Check in is verified through automation, allowing teams to detect problems easily.
